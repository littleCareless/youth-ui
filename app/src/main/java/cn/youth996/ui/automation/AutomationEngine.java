package cn.youth996.ui.automation;

import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.KeyEvent;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import cn.youth996.ui.core.MainActivity;
import cn.youth996.ui.vehicle.api.SignalId;
import cn.youth996.ui.vehicle.api.VehicleStates;
import cn.youth996.ui.vehicle.control.VehicleController;

/**
 * 自动化执行引擎。
 *
 * 周期性读取任务条件，在「不满足 → 满足」的上升沿执行动作组。
 * 条件来源（key 均为领域信号 id，与车型协议无关）：
 * - feature：车控层单信号读取
 * - vehicle：车控层行驶快照（档位/能量/门锁/胎压）
 * - adas：车控层驾驶辅助快照
 */
public final class AutomationEngine {

    private static final long POLL_INTERVAL_MS = 2500L;

    private static AutomationEngine instance;

    private final Context context;
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** 上一轮条件结果，用于检测上升沿 */
    private final Map<String, Boolean> lastMatched = new HashMap<>();
    /** 首次轮询只记录基线，不触发 */
    private final Set<String> initialized = new HashSet<>();
    /** 正在执行动作的任务，避免重复触发 */
    private final Set<String> executing = new HashSet<>();

    private boolean running;
    private boolean ticking;
    private TextToSpeech tts;
    private boolean ttsReady;
    private String pendingSpeech;
    private String appliedEngine = "";
    private int appliedRate = TtsSettings.DEFAULT_LEVEL;
    private int appliedPitch = TtsSettings.DEFAULT_LEVEL;
    private boolean fallbackTried;
    /** 指定声道播报时合成出的临时音频，按 utteranceId 索引（合成回调在子线程） */
    private final Map<String, SpeechFile> speechFiles = new ConcurrentHashMap<>();
    private int speechSeq;
    private MediaPlayer player;

    /** 一次「合成到文件」的产物：语音文件与要使用的播报声道 */
    private static final class SpeechFile {
        final File file;
        final int channel;

        SpeechFile(File file, int channel) {
            this.file = file;
            this.channel = channel;
        }
    }

    public interface ResultCallback {
        void onResult(boolean matched);
    }

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running || ticking) {
                return;
            }
            ticking = true;
            tickAll(() -> {
                ticking = false;
                if (running) {
                    handler.postDelayed(tickRunnable, POLL_INTERVAL_MS);
                }
            });
        }
    };

    private AutomationEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    public static synchronized AutomationEngine get(Context context) {
        if (instance == null) {
            instance = new AutomationEngine(context);
        }
        return instance;
    }

    public void start() {
        if (running) {
            return;
        }
        running = true;
        handler.removeCallbacks(tickRunnable);
        handler.post(tickRunnable);
    }

    public void stop() {
        running = false;
        handler.removeCallbacks(tickRunnable);
    }

    /** 任务配置变化后清空触发基线 */
    public void refresh() {
        lastMatched.clear();
        initialized.clear();
        executing.clear();
    }

    // 只从受系统保护的 BOOT_COMPLETED 广播进入，进程重建和刷新任务不算开机。
    private boolean bootHandled;

    public void onBootCompleted() {
        if (bootHandled) return;
        bootHandled = true;
        int count = android.provider.Settings.Global.getInt(context.getContentResolver(),
                android.provider.Settings.Global.BOOT_COUNT, -1);
        android.content.SharedPreferences prefs = context.getSharedPreferences(
                AutomationStore.PREFS_NAME, Context.MODE_PRIVATE);
        if (count >= 0) {
            if (prefs.getInt("last_handled_boot", -1) == count) return;
            prefs.edit().putInt("last_handled_boot", count).apply();
        }
        for (AutomationTask task : AutomationStore.all(context)) {
            if (!task.enabled || !hasBootCondition(task)) continue;
            AutomationTask check = task.copy();
            check.conditions.removeIf(c -> AutomationCatalog.SOURCE_BOOT.equals(c.source));
            if (check.conditions.isEmpty() || AutomationTask.LOGIC_OR.equals(task.logic)) {
                trigger(task);
            } else {
                evaluateTask(check, (matched, known) -> {
                    if (known && matched) trigger(task);
                });
            }
        }
    }

    private static boolean hasBootCondition(AutomationTask task) {
        for (AutomationTask.Condition c : task.conditions) {
            if (AutomationCatalog.SOURCE_BOOT.equals(c.source)) return true;
        }
        return false;
    }

    private void trigger(AutomationTask task) {
        if (executing.add(task.id)) runActions(task, () -> executing.remove(task.id));
    }

    private void tickAll(Runnable done) {
        List<AutomationTask> tasks = AutomationStore.all(context);
        List<AutomationTask> enabled = new ArrayList<>();
        for (AutomationTask task : tasks) {
            if (task.enabled && !task.conditions.isEmpty()) {
                // 开机事件在普通轮询时恒为假。仅“或”组合还需要监听其余条件。
                if (hasBootCondition(task) && (task.conditions.size() == 1
                        || !AutomationTask.LOGIC_OR.equals(task.logic))) continue;
                enabled.add(task);
            }
        }
        if (enabled.isEmpty()) {
            done.run();
            return;
        }
        evaluateTaskAt(enabled, 0, done);
    }

    private void evaluateTaskAt(List<AutomationTask> tasks, int index, Runnable done) {
        if (index >= tasks.size()) {
            done.run();
            return;
        }
        AutomationTask task = tasks.get(index);
        evaluateTask(task, (matched, known) -> {
            if (known) {
                if (!initialized.contains(task.id)) {
                    initialized.add(task.id);
                    lastMatched.put(task.id, matched);
                } else {
                    boolean previous = Boolean.TRUE.equals(lastMatched.get(task.id));
                    lastMatched.put(task.id, matched);
                    if (matched && !previous) trigger(task);
                }
            }
            evaluateTaskAt(tasks, index + 1, done);
        });
    }

    /** 立即评估任务条件（编辑器「测试」按钮也使用） */
    public void evaluate(AutomationTask task, ResultCallback callback) {
        evaluateTask(task, (matched, known) -> callback.onResult(matched));
    }

    private interface OutcomeCallback {
        void onResult(boolean matched, boolean known);
    }

    /** 求值过程中的状态：车辆/ADAS 数据缺失时标记为未知，不参与触发基线更新 */
    private static final class EvalState {
        boolean known = true;
    }

    /** 拉取条件需要的车辆 / ADAS 快照后求值 */
    private void evaluateTask(AutomationTask task, OutcomeCallback callback) {
        List<AutomationTask.Condition> conditions = task.conditions;
        if (conditions.isEmpty()) {
            callback.onResult(false, true);
            return;
        }
        boolean needVehicle = false;
        boolean needAdas = false;
        for (AutomationTask.Condition condition : conditions) {
            if (AutomationCatalog.SOURCE_VEHICLE.equals(condition.source)) {
                needVehicle = true;
            } else if (AutomationCatalog.SOURCE_ADAS.equals(condition.source)) {
                needAdas = true;
            }
        }
        final boolean fetchVehicle = needVehicle;
        final boolean fetchAdas = needAdas;
        if (fetchVehicle) {
            VehicleController.get(context).requestDriveState(context, (success, state) ->
                    loadAdasState(task, fetchAdas, success ? state : null, callback));
        } else {
            loadAdasState(task, fetchAdas, null, callback);
        }
    }

    private void loadAdasState(AutomationTask task, boolean needAdas,
                               VehicleStates.DriveState vehicle, OutcomeCallback callback) {
        if (!needAdas) {
            evaluateAt(task, 0, new ArrayList<>(), vehicle, null, new EvalState(), callback);
            return;
        }
        VehicleController.get(context).requestAdasState(context, (success, adas) ->
                evaluateAt(task, 0, new ArrayList<>(), vehicle, success ? adas : null,
                        new EvalState(), callback));
    }

    private void evaluateAt(AutomationTask task, int index, List<Boolean> results,
                            VehicleStates.DriveState state, VehicleStates.AdasState adas,
                            EvalState eval, OutcomeCallback callback) {
        if (index >= task.conditions.size()) {
            boolean matched = combine(task.logic, results);
            callback.onResult(matched, eval.known);
            return;
        }
        AutomationTask.Condition condition = task.conditions.get(index);
        if (AutomationCatalog.SOURCE_BOOT.equals(condition.source)) {
            results.add(false);
            evaluateAt(task, index + 1, results, state, adas, eval, callback);
            return;
        }
        if (AutomationCatalog.SOURCE_VEHICLE.equals(condition.source)) {
            int actual = vehicleValue(state, condition.key);
            results.add(actual >= 0 && compare(actual, condition.op, condition.value));
            evaluateAt(task, index + 1, results, state, adas, eval, callback);
            return;
        }
        if (AutomationCatalog.SOURCE_ADAS.equals(condition.source)) {
            int actual = adasValue(adas, condition.key, eval);
            results.add(actual >= 0 && compare(actual, condition.op, condition.value));
            evaluateAt(task, index + 1, results, state, adas, eval, callback);
            return;
        }
        SignalId signal = SignalId.fromId(condition.key);
        if (signal == null) {
            eval.known = false;
            results.add(false);
            evaluateAt(task, index + 1, results, state, adas, eval, callback);
            return;
        }
        VehicleController.get(context).readSignal(context, signal, (success, value, message) -> {
            boolean matched = success && compare(value, condition.op, condition.value);
            results.add(matched);
            evaluateAt(task, index + 1, results, state, adas, eval, callback);
        });
    }

    /** ADAS 状态取值；无法判断时标记为未知 */
    private int adasValue(VehicleStates.AdasState state, String key, EvalState eval) {
        if (state == null) {
            eval.known = false;
            return -1;
        }
        if ("lcc".equals(key)) {
            int value = state.laneKeepingActive;
            if (value < 0) {
                eval.known = false;
            }
            return value;
        }
        eval.known = false;
        return -1;
    }

    private boolean combine(String logic, List<Boolean> results) {
        if (results.isEmpty()) {
            return false;
        }
        if (AutomationTask.LOGIC_OR.equals(logic)) {
            for (Boolean result : results) {
                if (result) {
                    return true;
                }
            }
            return false;
        }
        for (Boolean result : results) {
            if (!result) {
                return false;
            }
        }
        return true;
    }

    private boolean compare(int actual, String op, int value) {
        switch (op) {
            case AutomationCatalog.OP_NE:
                return actual != value;
            case AutomationCatalog.OP_GT:
                return actual > value;
            case AutomationCatalog.OP_LT:
                return actual < value;
            case AutomationCatalog.OP_GE:
                return actual >= value;
            case AutomationCatalog.OP_LE:
                return actual <= value;
            case AutomationCatalog.OP_EQ:
            default:
                return actual == value;
        }
    }

    private int vehicleValue(VehicleStates.DriveState state, String key) {
        if (state == null) {
            return -1;
        }
        SignalId signal = SignalId.fromId(key);
        if (signal == null) {
            return -1;
        }
        switch (signal) {
            case GEAR:
                return state.gear;
            case ENERGY_PERCENT:
                return state.energyPercent;
            case ENERGY_RANGE_KM:
                return state.energyRangeKm;
            case DOOR_LOCK_ALL:
                return state.doorLocked;
            case TIRE_FL:
                return state.tireFl;
            case TIRE_FR:
                return state.tireFr;
            case TIRE_RL:
                return state.tireRl;
            case TIRE_RR:
                return state.tireRr;
            default:
                return -1;
        }
    }

    /** 顺序执行动作组 */
    public void runActions(AutomationTask task, Runnable done) {
        if (task.actions.isEmpty()) {
            if (done != null) {
                done.run();
            }
            return;
        }
        executeAction(task, 0, done);
    }

    private void executeAction(AutomationTask task, int index, Runnable done) {
        if (index >= task.actions.size()) {
            if (done != null) {
                done.run();
            }
            return;
        }
        AutomationTask.Action action = task.actions.get(index);
        switch (action.type) {
            case "delay":
                handler.postDelayed(() -> executeAction(task, index + 1, done),
                        Math.max(0, action.delayMs));
                return;
            case "feature": {
                SignalId signal = SignalId.fromId(action.key);
                if (signal == null) {
                    executeAction(task, index + 1, done);
                    return;
                }
                VehicleController.get(context).writeSignal(context, signal, action.value,
                        (success, message) -> executeAction(task, index + 1, done));
                return;
            }
            case "trunk":
                VehicleController.get(context).setTrunkOpen(context, action.value == 1,
                        (success, message) -> executeAction(task, index + 1, done));
                return;
            case "windows":
                // 全部车窗：action.value 为开度百分比
                VehicleController.get(context).setAllWindows(context, action.value,
                        (success, message) -> executeAction(task, index + 1, done));
                return;
            case "lock":
                VehicleController.get(context).setDoorLocked(context, action.value == 1,
                        (success, message) -> executeAction(task, index + 1, done));
                return;
            case "tts":
                speak(action.text);
                break;
            case AutomationCatalog.ACTION_DESKTOP:
                try {
                    context.startActivity(new Intent(context, MainActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (RuntimeException e) {
                    android.util.Log.e("AutomationEngine", "返回桌面失败", e);
                }
                break;
            case "app":
                launchApp(action.packageName);
                break;
            case "music":
                dispatchMediaKey(action.value);
                break;
            case "volume":
                setVolume(action.value);
                break;
            default:
                break;
        }
        executeAction(task, index + 1, done);
    }

    /** 设置页「试听」：按当前语音设置与播报声道直接播报一段示例语音 */
    public void preview(String text) {
        speak(text);
    }

    private void speak(String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        String engine = TtsSettings.getEngine(context);
        int rate = TtsSettings.getRateLevel(context);
        int pitch = TtsSettings.getPitchLevel(context);
        if (tts != null && (!engine.equals(appliedEngine)
                || rate != appliedRate || pitch != appliedPitch)) {
            // 语音设置发生变化，重建引擎实例后按新配置播报
            resetTts();
        }
        pendingSpeech = text;
        if (tts == null) {
            appliedEngine = engine;
            appliedRate = rate;
            appliedPitch = pitch;
            fallbackTried = false;
            createTts(engine);
            return;
        }
        if (!ttsReady) {
            return;
        }
        String pending = pendingSpeech;
        pendingSpeech = null;
        playSpeech(pending);
    }

    /**
     * 按「播报声道」播放。
     *
     * 跟随系统：直接交给语音引擎朗读。
     * 指定声道：先合成到临时文件，再用该声道号作为 legacy streamType 播放，
     * 与高德「声音调试 - 音频通道」的效果一致（声道号即 AudioTrack 的 streamType）。
     */
    private void playSpeech(String text) {
        int channel = TtsSettings.getChannel(context);
        if (channel < TtsSettings.CHANNEL_MIN) {
            tts.speak(text, TextToSpeech.QUEUE_ADD, null, "automation");
            return;
        }
        String utteranceId = "channel_" + (speechSeq++);
        File file = new File(context.getCacheDir(), utteranceId + ".wav");
        speechFiles.put(utteranceId, new SpeechFile(file, channel));
        if (tts.synthesizeToFile(text, new Bundle(), file, utteranceId)
                != TextToSpeech.SUCCESS) {
            // 引擎不支持合成到文件时退回普通播报
            speechFiles.remove(utteranceId);
            tts.speak(text, TextToSpeech.QUEUE_ADD, null, "automation");
        }
    }

    /** 合成完成后把临时音频按指定声道播出 */
    private void playSpeechFile(SpeechFile speech) {
        releasePlayer();
        MediaPlayer mp = new MediaPlayer();
        try {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setLegacyStreamType(speech.channel)
                    .build());
            cn.youth996.ui.vehicle.control.VehicleAudio.requestVoiceFocus(context);
            mp.setDataSource(speech.file.getAbsolutePath());
            mp.setOnCompletionListener(p -> {
                p.release();
                if (player == p) {
                    player = null;
                }
                speech.file.delete();
                cn.youth996.ui.vehicle.control.VehicleAudio.abandonVoiceFocus(context);
            });
            mp.setOnErrorListener((p, what, extra) -> {
                p.release();
                if (player == p) {
                    player = null;
                }
                speech.file.delete();
                return true;
            });
            mp.prepare();
            mp.start();
            player = mp;
        } catch (Exception e) {
            mp.release();
            speech.file.delete();
            android.util.Log.w("AutomationEngine", "按声道 " + speech.channel + " 播报失败", e);
        }
    }

    private void releasePlayer() {
        if (player != null) {
            try {
                player.release();
            } catch (Exception ignored) {
            }
            player = null;
        }
    }

    private final UtteranceProgressListener progressListener = new UtteranceProgressListener() {
        @Override
        public void onStart(String utteranceId) {
        }

        @Override
        public void onDone(String utteranceId) {
            // 合成结果在子线程回调，播放交给主线程
            SpeechFile speech = speechFiles.remove(utteranceId);
            if (speech != null) {
                handler.post(() -> playSpeechFile(speech));
            }
        }

        @Override
        public void onError(String utteranceId) {
            SpeechFile speech = speechFiles.remove(utteranceId);
            if (speech != null) {
                speech.file.delete();
            }
        }
    };

    private void createTts(String engine) {
        TextToSpeech.OnInitListener listener = status -> {
            if (status == TextToSpeech.SUCCESS && tts != null) {
                tts.setLanguage(Locale.SIMPLIFIED_CHINESE);
                // T3113C 语音组6: usage16（hm fd3e654），不借用百度/CarLife 标签
                tts.setAudioAttributes(cn.youth996.ui.vehicle.api.AudioChannel.VOICE.attributes());
                tts.setSpeechRate(TtsSettings.toFloat(appliedRate));
                tts.setPitch(TtsSettings.toFloat(appliedPitch));
                tts.setOnUtteranceProgressListener(progressListener);
                ttsReady = true;
                String pending = pendingSpeech;
                pendingSpeech = null;
                if (pending != null) {
                    playSpeech(pending);
                }
                return;
            }
            resetTts();
            if (!engine.isEmpty() && !fallbackTried) {
                // 指定的语音引擎不可用时，回退到系统默认引擎再试一次
                fallbackTried = true;
                createTts("");
            }
        };
        try {
            tts = engine.isEmpty()
                    ? new TextToSpeech(context, listener)
                    : new TextToSpeech(context, listener, engine);
        } catch (Exception e) {
            tts = null;
            ttsReady = false;
        }
    }

    private void resetTts() {
        ttsReady = false;
        for (SpeechFile speech : speechFiles.values()) {
            speech.file.delete();
        }
        speechFiles.clear();
        if (tts != null) {
            try {
                tts.shutdown();
            } catch (Exception ignored) {
            }
            tts = null;
        }
    }

    private void launchApp(String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return;
        }
        try {
            Intent intent = context.getPackageManager().getLaunchIntentForPackage(packageName);
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
            }
        } catch (Exception ignored) {
        }
    }

    private void dispatchMediaKey(int mode) {
        int keyCode;
        switch (mode) {
            case 1:
                keyCode = KeyEvent.KEYCODE_MEDIA_NEXT;
                break;
            case 2:
                keyCode = KeyEvent.KEYCODE_MEDIA_PREVIOUS;
                break;
            case 0:
            default:
                keyCode = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
                break;
        }
        AudioManager audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audioManager == null) {
            return;
        }
        try {
            audioManager.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
            audioManager.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
        } catch (Exception ignored) {
        }
    }

    private void setVolume(int percent) {
        AudioManager audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audioManager == null) {
            return;
        }
        try {
            // T3113C: 媒体音量是 Car 音量组0，STREAM_MUSIC 不等同组0（hm fd3e654）
            cn.youth996.ui.vehicle.control.VehicleAudio.setMediaVolumePercent(context, percent);
        } catch (Exception ignored) {
        }
    }
}
