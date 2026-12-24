package cn.youth996.ui.vehicle.protocol.hk;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.media.AudioManager;
import android.os.IBinder;
import android.provider.Settings;

import java.util.Map;
import java.util.HashMap;
import static cn.youth996.ui.vehicle.protocol.hk.Dl3cReadings.*;

/** Per-screen read-only Car session. All reflection and reads run on the sampling worker. */
public final class Dl3cMonitor implements ServiceConnection {
    private final Context context;
    private Object car, manager;
    private volatile boolean connected;
    private volatile int generation;
    private int loaded = -1;
    private final Map<Integer, int[]> areas = new HashMap<>();
    private volatile String status = "连接中";
    private final long startedAt = android.os.SystemClock.elapsedRealtime();

    public Dl3cMonitor(Context context) {
        this.context = context.getApplicationContext();
        try {
            Class<?> api = Class.forName("android.car.Car");
            car = api.getMethod("createCar", Context.class, ServiceConnection.class)
                    .invoke(null, this.context, this);
            api.getMethod("connect").invoke(car);
        } catch (Exception | LinkageError e) {
            status = "不可用 · " + reason(e);
        }
    }

    @Override public void onServiceConnected(ComponentName name, IBinder service) {
        generation++;
        connected = true;
    }

    @Override public void onServiceDisconnected(ComponentName name) {
        status = "连接中断";
        connected = false;
    }

    public void close() {
        if (car == null) return;
        try {
            car.getClass().getMethod("disconnect").invoke(car);
        } catch (Exception ignored) { }
    }

    private static String reason(Throwable e) {
        Throwable cause = e.getCause() == null ? e : e.getCause();
        return cause instanceof SecurityException ? "权限不足" : cause.getClass().getSimpleName();
    }

    private void load() throws Exception {
        int current = generation;
        manager = car.getClass().getMethod("getCarManager", String.class).invoke(car, "property");
        loaded = current;
        areas.clear();
        try {
            loadZones();
        } catch (Exception ignored) {
            // Some firmware allows individual properties but denies enumeration.
            areas.clear();
        }
    }

    private void loadZones() throws Exception {
        Object list = manager.getClass().getMethod("getPropertyList").invoke(manager);
        for (Object cfg : (Iterable<?>) list) {
            Class<?> type = cfg.getClass();
            int id = (Integer) type.getMethod("getPropertyId").invoke(cfg);
            if (id != DOOR && id != WINDOW) continue;
            areas.put(id, (int[]) type.getMethod("getAreaIds").invoke(cfg));
        }
    }

    private Object read(Map<String,String> out, String label, int id, int area, Object unit) {
        try {
            Object p = manager.getClass().getMethod("getProperty", int.class, int.class)
                    .invoke(manager, id, area);
            if (p == null) {
                out.put(label, "无数据");
                return null;
            }
            int state = (Integer) p.getClass().getMethod("getStatus").invoke(p);
            Object v = p.getClass().getMethod("getValue").invoke(p);
            if (state != 0 || (!(v instanceof Number) && !(v instanceof Boolean))) {
                out.put(label, state != 0 ? "不可用 · 状态 " + state : "无有效值");
                return null;
            }
            out.put(label, format(id, v, unit) + "   原值 " + v);
            return v;
        } catch (Exception e) {
            out.put(label, reason(e));
            return null;
        }
    }

    public void sample(Map<String,String> out) {
        if (connected) {
            try {
                if (loaded != generation) load();
                out.put("车辆服务", "已连接");
                read(out, "点火", IGNITION, 0, null);
                read(out, "发动机", ENGINE, 0, null);
                read(out, "选挡（候选）", GEAR, 0, null);
                read(out, "驻车制动（非 EPB 读数）", BRAKE, 0, null);
                Object unit = read(out, "速度单位", UNIT, 0, null);
                read(out, "仪表车速", SPEED, 0, unit);
                read(out, "剩余续航", RANGE, 0, null);
                optional(out, "标准车速", STANDARD_SPEED, "SPEED");
                optional(out, "低油量报警", LOW, "ENERGY");
                zones(out, "车门", DOOR);
                zones(out, "车窗", WINDOW);
                if (!connected || generation != loaded) {
                    out.clear();
                    out.put("车辆服务", "连接已变化，等待读取");
                }
            } catch (Exception e) {
                out.put("车辆服务", reason(e));
            }
        } else {
            out.put("车辆服务", "连接中".equals(status) &&
                    android.os.SystemClock.elapsedRealtime() - startedAt > 5000 ? "连接超时" : status);
        }
        for (String key : new String[]{"RADIO_HAS_AUDIO_FOCUS", "LAST_MEDIA_MODE", "AV_MODE"}) {
            String name = key.equals("AV_MODE") ? "AV 模式" :
                    key.equals("LAST_MEDIA_MODE") ? "上次媒体模式" : "收音机焦点";
            try {
                int n = Settings.Global.getInt(context.getContentResolver(), "android.extension.car." + key);
                String decoded = key.equals("LAST_MEDIA_MODE") ?
                        (n == 1 || n == 2 ? "FM" : n == 3 ? "AM" : "") :
                        key.equals("RADIO_HAS_AUDIO_FOCUS") ? (n == 1 ? "获得" : n == 0 ? "未获得" : "") : "";
                out.put(name, decoded + "   原值 " + n);
            } catch (Exception e) {
                out.put(name, reason(e));
            }
        }
        try {
            AudioManager audio = context.getSystemService(AudioManager.class);
            int stream = AudioManager.STREAM_MUSIC;
            out.put("系统媒体音量", audio.getStreamVolume(stream) + " / " + audio.getStreamMaxVolume(stream));
            out.put("系统媒体静音", audio.isStreamMute(stream) ? "是" : "否");
            out.put("系统音乐活动", audio.isMusicActive() ? "是" : "否");
        } catch (RuntimeException e) {
            out.put("系统音频", reason(e));
        }
    }

    private void optional(Map<String,String> out, String label, int id, String permission) {
        if (context.checkSelfPermission("android.car.permission.CAR_" + permission) == 0)
            read(out, label, id, 0, null);
        else out.put(label, "未授权或系统不支持");
    }

    private void zones(Map<String,String> out, String name, int id) {
        int[] ids = areas.get(id);
        if (ids == null || ids.length == 0) out.put(name, "未发现区域");
        else for (int area : ids) read(out, name + " · 区域 " + area, id, area, null);
    }
}
