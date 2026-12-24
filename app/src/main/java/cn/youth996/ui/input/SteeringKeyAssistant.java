package cn.youth996.ui.input;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import android.view.KeyEvent;

import cn.youth996.ui.core.YouthAccessibilityService;
import cn.youth996.ui.vehicle.api.SignalId;
import cn.youth996.ui.vehicle.api.VehicleProfile;
import cn.youth996.ui.vehicle.api.VehicleStates;
import cn.youth996.ui.vehicle.control.VehicleController;

/**
 * 方向盘方控。
 *
 * 通过无障碍服务的按键过滤能力接管方向盘上的音量键与切歌键：
 *   - 空调方控：在原车空调界面下，音量±调节温度，上一首/下一首调节风量；
 *   - 360影像方控：在 360 全景界面下，方向盘按键切换前/后/左/右视角。
 *
 * 逻辑：读取车辆当前状态后按 ±1 相对调节，再通过车控层下发。
 * 原厂空调/360 应用包名来自车型档案，未声明时界面判断恒为 false，
 * 方控不拦截任何按键，保留原车默认行为。
 *
 * 只有在对应界面生效，其他界面不拦截按键，避免影响正常媒体控制。
 */
public final class SteeringKeyAssistant {

    private static final String TAG = "SteeringKeyAssistant";

    public static final String PREFS_NAME = "key_assistant_settings";
    public static final String KEY_AC_MODE = "system_ac_keyhelper_mode";
    public static final String KEY_AVC_MODE = "system_avc_keyhelper_mode";

    private VehicleProfile profile() {
        return VehicleController.get(service).profile();
    }

    private String factoryHvacPackage() {
        String pkg = profile().factoryHvacPackage;
        return pkg != null ? pkg : "";
    }

    /** 尚未读到车辆状态时的调整基准（与桌面空调面板默认值一致） */
    private static final int DEFAULT_TEMP = 26;
    private static final int DEFAULT_WIND = 0;

    private static final int ACTION_TEMP_UP = 1;
    private static final int ACTION_TEMP_DOWN = 2;
    private static final int ACTION_MEDIA_PREVIOUS = 3;
    private static final int ACTION_MEDIA_NEXT = 4;

    private final YouthAccessibilityService service;
    private String foregroundPackage = "";
    /** 已消费 ACTION_DOWN 的按键，需同步消费对应的 ACTION_UP */
    private int consumedKeyCode = -1;

    /** 空调状态缓存：进入空调界面及每次下发后刷新，用于相对调节 */
    private int cachedTemp = -1;
    private int cachedWind = -1;

    public SteeringKeyAssistant(YouthAccessibilityService service) {
        this.service = service;
    }

    public static boolean isAcModeEnabled(Context context) {
        return prefs(context).getBoolean(KEY_AC_MODE, false);
    }

    public static boolean isAvcModeEnabled(Context context) {
        return prefs(context).getBoolean(KEY_AVC_MODE, false);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** 当前记录的前台包名（供无障碍服务输出调试日志） */
    public String getForegroundPackage() {
        return foregroundPackage;
    }

    /** 由无障碍服务在窗口切换时同步当前前台包名 */
    public void onForegroundPackage(String packageName) {
        if (packageName == null) {
            return;
        }
        boolean changed = !packageName.equals(foregroundPackage);
        foregroundPackage = packageName;
        if (changed && isAirConditioningForeground() && isAcModeEnabled(service)) {
            refreshAcState();
        }
    }

    /**
     * 处理按键事件。
     *
     * @return true 表示已接管该按键，不再向下传递
     */
    public boolean handleKeyEvent(KeyEvent event) {
        if (event == null) {
            return false;
        }
        int keyCode = event.getKeyCode();
        int action = event.getAction();

        if (action == KeyEvent.ACTION_UP) {
            if (keyCode == consumedKeyCode) {
                consumedKeyCode = -1;
                return true;
            }
            return false;
        }
        if (action != KeyEvent.ACTION_DOWN) {
            return false;
        }

        int command = resolveCommand(keyCode);
        if (command == 0) {
            return false;
        }

        // 命中对应界面后整组按键都交由方控处理，避免误触媒体音量
        if (isAcModeEnabled(service) && isAcInterfaceVisible()) {
            performAcCommand(command);
            consumedKeyCode = keyCode;
            return true;
        }

        // 360 全景：不依赖前台包名（系统浮层窗口通常不上报窗口状态变化），
        // 直接在所有窗口中查找视角按钮，找到才接管按键。
        if (isAvcModeEnabled(service) && performAvcCommand(command)) {
            consumedKeyCode = keyCode;
            return true;
        }

        return false;
    }

    private int resolveCommand(int keyCode) {
        if (keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) {
            return ACTION_MEDIA_NEXT;
        }
        if (keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS) {
            return ACTION_MEDIA_PREVIOUS;
        }
        String name = KeyEvent.keyCodeToString(keyCode);
        if ("KEYCODE_AUTO_VOLUME_UP".equals(name) || "KEYCODE_VOLUME_UP".equals(name)) {
            return ACTION_TEMP_UP;
        }
        if ("KEYCODE_AUTO_VOLUME_DOWN".equals(name) || "KEYCODE_VOLUME_DOWN".equals(name)) {
            return ACTION_TEMP_DOWN;
        }
        return 0;
    }

    private boolean isAirConditioningForeground() {
        String pkg = factoryHvacPackage();
        return !pkg.isEmpty() && pkg.equals(foregroundPackage);
    }

    /** 空调界面判断：前台包名之外再查一次窗口列表，避免漏掉窗口状态事件 */
    private boolean isAcInterfaceVisible() {
        String pkg = factoryHvacPackage();
        return isAirConditioningForeground()
                || (!pkg.isEmpty() && service.isWindowVisible(pkg));
    }

    // ==================== 空调方控 ====================

    /** 进入空调界面时同步一次真实状态，后续按键基于该状态做相对调节 */
    private void refreshAcState() {
        VehicleController.get(service).requestHvacState(service, (success, message, state) -> {
            if (success && state != null) {
                applyAcState(state);
            }
        });
    }

    private void applyAcState(VehicleStates.HvacState state) {
        if (state == null) {
            return;
        }
        VehicleProfile profile = profile();
        if (state.tempSet >= profile.hvacTempMinC && state.tempSet <= profile.hvacTempMaxC) {
            cachedTemp = state.tempSet;
        }
        if (state.fanLevel >= 0 && state.fanLevel <= profile.hvacFanMax) {
            cachedWind = state.fanLevel;
        }
    }

    private void performAcCommand(int command) {
        // 优先使用核心服务最近一次轮询到的状态（桌面/全局栏会持续刷新）
        applyAcState(VehicleController.get(service).lastHvacState());
        VehicleProfile profile = profile();
        if (cachedTemp < profile.hvacTempMinC) {
            cachedTemp = Math.min(DEFAULT_TEMP, profile.hvacTempMaxC);
        }
        if (cachedWind < 0) {
            cachedWind = DEFAULT_WIND;
        }

        switch (command) {
            case ACTION_TEMP_UP: {
                if (cachedTemp >= profile.hvacTempMaxC) {
                    Log.i(TAG, "空调方控: 已达到最高温度 " + cachedTemp);
                    return;
                }
                int target = cachedTemp + 1;
                cachedTemp = target;
                sendAcValue(SignalId.HVAC_TEMP_SET, target);
                break;
            }
            case ACTION_TEMP_DOWN: {
                if (cachedTemp <= profile.hvacTempMinC) {
                    Log.i(TAG, "空调方控: 已达到最低温度 " + cachedTemp);
                    return;
                }
                int target = cachedTemp - 1;
                cachedTemp = target;
                sendAcValue(SignalId.HVAC_TEMP_SET, target);
                break;
            }
            case ACTION_MEDIA_NEXT: {
                if (cachedWind >= profile.hvacFanMax) {
                    Log.i(TAG, "空调方控: 已达到最大风量 " + cachedWind);
                    return;
                }
                int target = cachedWind + 1;
                cachedWind = target;
                sendAcValue(SignalId.HVAC_FAN_LEVEL, target);
                break;
            }
            case ACTION_MEDIA_PREVIOUS: {
                if (cachedWind <= 0) {
                    Log.i(TAG, "空调方控: 已达到最小风量 " + cachedWind);
                    return;
                }
                int target = cachedWind - 1;
                cachedWind = target;
                sendAcValue(SignalId.HVAC_FAN_LEVEL, target);
                break;
            }
            default:
                break;
        }
    }

    private void sendAcValue(SignalId signal, int value) {
        Log.i(TAG, "空调方控: " + signal.id + "=" + value);
        VehicleController.get(service).setHvac(service, signal, value, (success, message, state) -> {
            if (!success) {
                Log.w(TAG, "空调方控下发失败: " + signal.id + "=" + value + ", " + message);
                // 下发失败时回读真实状态，撤销本地乐观值
                refreshAcState();
                return;
            }
            if (state != null) {
                applyAcState(state);
            }
        });
    }

    // ==================== 360 全景影像方控 ====================

    /**
     * 360 影像方控：原厂 360 应用的包名/控件待各车型实车确认，确认前不接管按键。
     */
    private boolean performAvcCommand(int command) {
        return false;
    }
}
