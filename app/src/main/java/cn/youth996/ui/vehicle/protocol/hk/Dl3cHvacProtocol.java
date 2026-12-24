/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.vehicle.protocol.hk;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.util.Log;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import cn.youth996.ui.vehicle.api.SignalId;
import cn.youth996.ui.vehicle.api.VehicleProfile;
import cn.youth996.ui.vehicle.protocol.VehicleProtocol;

/**
 * 凯酷 DL3C 空调协议（HUMAX T3113C，Android 9）：CarEx 反射通道。
 *
 * 映射依据《桌面空调接入指南》（原厂调用 + HAL 静态映射，89 条操作
 * 离线编解码通过，未做实车写入验收）。所有属性 ID/原始值换算只在本类：
 * - 温度 raw 6..26 = 17.0..27.0℃（半度步进；领域层暂取整度），1=LO 254=HI
 * - 风量 raw 0=OFF 1=零档 2..9=一至八档；开机=auto.on，关机=blower 写 0
 * - 风向 raw 1..4（面/面脚/脚/脚+前挡），领域 0..3；raw 0=模式关
 * - 同步开写 2 读 1，关写 1 读 2；AUTO 只确认开启，关闭未证实故拒绝写关
 * - 座椅单状态互斥：2=关 3..5=通风一至三档 6..8=加热一至三档
 * - 方向盘加热 1=开 0=关（不反向）；选装配置决定信号是否可用
 *
 * 连接/订阅：厂商回调类无法用动态代理实现，改单线程轮询快照
 * （800ms，约 20 个属性），读走缓存、写后立即补帧；断线清空缓存，
 * 不重放旧指令。属性可见性以 getPropertyList() 运行时配置为准。
 */
public final class Dl3cHvacProtocol implements VehicleProtocol, ServiceConnection {

    private static final String TAG = "Dl3cHvacProtocol";

    // RX 属性
    private static final int RX_TEMP = 624959489;          // area 1 主驾 / 4 副驾
    private static final int RX_BLOWER = 356517120;        // area 117
    private static final int RX_DIRECTION = 557850629;
    private static final int RX_AUTO = 354419978;          // Boolean area 117
    private static final int RX_AC = 354419973;            // Boolean area 117
    private static final int RX_CYCLE = 354419976;         // Boolean area 117
    private static final int RX_SYNC = 557850646;
    private static final int RX_DEFROST = 591405064;       // area 1 前 / 2 后
    private static final int RX_AIR_CLEAN = 557850630;
    private static final int RX_SEAT = 624959512;          // area 1 主驾 / 4 副驾
    private static final int RX_SEAT_CONFIG = 624959511;   // area 1 / 4
    private static final int RX_STEERING_HEAT = 289408269;
    private static final int RX_STEERING_CONFIG = 557850658;
    private static final int RX_OPERATE = 557850631;
    private static final int RX_TEMP_OUTSIDE = 557850627;
    private static final int RX_IGNITION = 289408009;
    private static final int RX_ENGINE = 557846530;
    private static final int RX_STARTSTOP1 = 557846531;
    private static final int RX_STARTSTOP2 = 557846532;

    // TX 属性（全部 setIntProperty）
    private static final int TX_TEMP = 624961539;          // area 1 / 4
    private static final int TX_BLOWER = 557852680;
    private static final int TX_DIRECTION = 557852681;
    private static final int TX_AUTO = 557852688;
    private static final int TX_AC = 557852690;
    private static final int TX_CYCLE = 557852689;
    private static final int TX_SYNC = 557852677;
    private static final int TX_DEFROST = 591407123;       // area 1 / 2
    private static final int TX_AIR_CLEAN = 557852693;
    private static final int TX_SEAT = 624961558;          // area 1 / 4
    private static final int TX_STEERING_HEAT = 557852695;

    private static final int[][] POLL_FIELDS = {
            {RX_TEMP, 1}, {RX_TEMP, 4}, {RX_BLOWER, 117}, {RX_DIRECTION, 0},
            {RX_AUTO, 117}, {RX_AC, 117}, {RX_CYCLE, 117}, {RX_SYNC, 0},
            {RX_DEFROST, 1}, {RX_DEFROST, 2}, {RX_AIR_CLEAN, 0},
            {RX_SEAT, 1}, {RX_SEAT, 4}, {RX_SEAT_CONFIG, 1}, {RX_SEAT_CONFIG, 4},
            {RX_STEERING_HEAT, 0}, {RX_STEERING_CONFIG, 0}, {RX_OPERATE, 0},
            {RX_TEMP_OUTSIDE, 0}, {RX_IGNITION, 0}, {RX_ENGINE, 0},
            {RX_STARTSTOP1, 0}, {RX_STARTSTOP2, 0},
    };

    private final VehicleProfile profile;
    private final Map<String, Object> cache = new ConcurrentHashMap<>();
    private final Set<Integer> readableIds = new HashSet<>();
    private final Set<Integer> writableIds = new HashSet<>();
    private final ScheduledExecutorService worker =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "dl3c-hvac");
                t.setDaemon(true);
                return t;
            });

    private volatile Object car;
    private volatile Object hvacManager;
    private volatile Object propertyManager;
    private volatile boolean started;
    private volatile boolean polling;

    public Dl3cHvacProtocol(VehicleProfile profile) {
        this.profile = profile;
    }

    @Override
    public VehicleProfile profile() {
        return profile;
    }

    @Override
    public boolean isConnected() {
        return hvacManager != null && propertyManager != null;
    }

    @Override
    public synchronized void ensureStarted(Context context) {
        if (started || context == null) {
            return;
        }
        started = true;
        try {
            Class<?> api = Class.forName("android.extension.car.CarEx");
            car = api.getMethod("createCar", Context.class, ServiceConnection.class)
                    .invoke(null, context.getApplicationContext(), this);
            if (car == null) {
                Log.w(TAG, "CarEx 不可用，空调通道降级为未接通");
                return;
            }
            api.getMethod("connect").invoke(car);
        } catch (Throwable e) {
            Log.w(TAG, "CarEx 连接失败，空调通道降级为未接通: " + unwrap(e));
        }
    }

    @Override
    public void onScreenWake() {
        if (isConnected()) {
            worker.execute(this::refreshSnapshot);
        }
    }

    @Override
    public void onServiceConnected(ComponentName name, IBinder service) {
        worker.execute(() -> {
            try {
                Method manager = car.getClass().getMethod("getCarManager", String.class);
                hvacManager = manager.invoke(car, "hvac");
                propertyManager = manager.invoke(car, "property");
                loadPropertyConfig();
                refreshSnapshot();
                startPolling();
                Log.i(TAG, "CarEx 已连接 readable=" + readableIds.size()
                        + " writable=" + writableIds.size());
            } catch (Throwable e) {
                Log.w(TAG, "CarEx 初始化失败: " + unwrap(e));
                hvacManager = null;
                propertyManager = null;
            }
        });
    }

    @Override
    public void onServiceDisconnected(ComponentName name) {
        hvacManager = null;
        propertyManager = null;
        cache.clear();
        Log.w(TAG, "CarEx 连接中断，快照已失效");
    }

    private void loadPropertyConfig() throws Exception {
        readableIds.clear();
        writableIds.clear();
        Object list = propertyManager.getClass().getMethod("getPropertyList")
                .invoke(propertyManager);
        if (!(list instanceof Iterable)) {
            return;
        }
        for (Object config : (Iterable<?>) list) {
            int id = (Integer) config.getClass().getMethod("getPropertyId").invoke(config);
            int access = (Integer) config.getClass().getMethod("getAccess").invoke(config);
            if ((access & 1) != 0) {
                readableIds.add(id);
            }
            if ((access & 2) != 0) {
                writableIds.add(id);
            }
        }
    }

    private synchronized void startPolling() {
        if (polling) {
            return;
        }
        polling = true;
        worker.scheduleWithFixedDelay(() -> {
            if (isConnected()) {
                refreshSnapshot();
            }
        }, 800, 800, TimeUnit.MILLISECONDS);
    }

    private void refreshSnapshot() {
        Object properties = propertyManager;
        if (properties == null) {
            return;
        }
        for (int[] field : POLL_FIELDS) {
            int id = field[0];
            int area = field[1];
            if (!readableIds.isEmpty() && !readableIds.contains(id)) {
                continue;
            }
            try {
                Object value = properties.getClass()
                        .getMethod("getProperty", int.class, int.class)
                        .invoke(properties, id, area);
                if (value == null) {
                    cache.remove(key(id, area));
                    continue;
                }
                int status = (Integer) value.getClass().getMethod("getStatus").invoke(value);
                Object raw = value.getClass().getMethod("getValue").invoke(value);
                if (status == 0 && raw != null) {
                    cache.put(key(id, area), raw);
                } else {
                    cache.remove(key(id, area));
                }
            } catch (Throwable e) {
                cache.remove(key(id, area));
            }
        }
    }

    private static String key(int id, int area) {
        return id + "/" + area;
    }

    private Integer rawInt(int id, int area) {
        Object raw = cache.get(key(id, area));
        return raw instanceof Integer ? (Integer) raw : null;
    }

    private Boolean rawBool(int id, int area) {
        Object raw = cache.get(key(id, area));
        if (raw instanceof Boolean) {
            return (Boolean) raw;
        }
        if (raw instanceof Integer) {
            return (Integer) raw != 0;
        }
        return null;
    }

    @Override
    public void read(Context context, SignalId[] signals, ReadCallback callback) {
        ensureStarted(context);
        if (!isConnected()) {
            callback.onResult(false, new HashMap<>());
            return;
        }
        Map<SignalId, Integer> values = new HashMap<>();
        for (SignalId signal : signals) {
            Integer value = decode(signal);
            if (value != null) {
                values.put(signal, value);
            }
        }
        callback.onResult(true, values);
    }

    @Override
    public void appendDiagnostics(Map<String, String> out) {
        out.put("空调服务", isConnected() ? "已连接" : "未连接");
        if (!isConnected()) return;
        for (int id : new int[]{RX_IGNITION, RX_ENGINE, RX_STARTSTOP1, RX_STARTSTOP2}) {
            Integer raw = rawInt(id, 0);
            String name = id == RX_IGNITION ? "点火" : id == RX_ENGINE ? "发动机" :
                    id == RX_STARTSTOP1 ? "启停 1" : "启停 2";
            out.put("CarEx · " + name, raw == null ? "无数据" :
                    Dl3cReadings.format(id, raw, null) + "   原值 " + raw);
        }
        diagnostic(out, "主驾温度", SignalId.HVAC_TEMP_SET, RX_TEMP, 1, " ℃");
        diagnostic(out, "副驾温度", SignalId.HVAC_TEMP_SET_PASSENGER, RX_TEMP, 4, " ℃");
        diagnostic(out, "车外温度", SignalId.HVAC_TEMP_OUTSIDE, RX_TEMP_OUTSIDE, 0, " ℃");
        diagnostic(out, "风量", SignalId.HVAC_FAN_LEVEL, RX_BLOWER, 117, " 档");
        diagnostic(out, "A/C", SignalId.HVAC_COMPRESSOR, RX_AC, 117, null);
        diagnostic(out, "内循环", SignalId.HVAC_CYCLE_INNER, RX_CYCLE, 117, null);
        diagnostic(out, "自动空调", SignalId.HVAC_AUTO, RX_AUTO, 117, null);
        diagnostic(out, "双区同步", SignalId.HVAC_SYNC, RX_SYNC, 0, null);
        diagnostic(out, "主驾加热", SignalId.SEAT_HEAT_DRIVER, RX_SEAT, 1, " 档");
        diagnostic(out, "主驾通风", SignalId.SEAT_VENT_DRIVER, RX_SEAT, 1, " 档");
        diagnostic(out, "副驾加热", SignalId.SEAT_HEAT_PASSENGER, RX_SEAT, 4, " 档");
        diagnostic(out, "副驾通风", SignalId.SEAT_VENT_PASSENGER, RX_SEAT, 4, " 档");
    }

    private void diagnostic(Map<String, String> out, String name, SignalId signal,
                            int id, int area, String unit) {
        Object raw = cache.get(key(id, area));
        Integer value = decode(signal);
        String text = value == null ? "未知" : unit != null ? value + unit : value == 1 ? "开" : "关";
        out.put(name, raw instanceof Number || raw instanceof Boolean ? text + "   原值 " + raw : "无数据");
    }

    private Integer decode(SignalId signal) {
        switch (signal) {
            case HVAC_POWER: {
                Integer operate = rawInt(RX_OPERATE, 0);
                Integer blower = rawInt(RX_BLOWER, 117);
                if (operate == null || operate == 0 || operate == 3) {
                    return null;
                }
                if (operate == 2) {
                    return 0;
                }
                return blower != null && blower >= 1 ? 1 : 0;
            }
            case HVAC_COMPRESSOR: {
                Boolean ac = rawBool(RX_AC, 117);
                return ac == null ? null : (ac ? 1 : 0);
            }
            case HVAC_CYCLE_INNER: {
                Boolean cycle = rawBool(RX_CYCLE, 117);
                return cycle == null ? null : (cycle ? 1 : 0);
            }
            case HVAC_AUTO: {
                Boolean auto = rawBool(RX_AUTO, 117);
                return auto == null ? null : (auto ? 1 : 0);
            }
            case HVAC_DEFROST_FRONT: {
                Integer v = rawInt(RX_DEFROST, 1);
                return v == null ? null : (v == 1 ? 1 : 0);
            }
            case HVAC_DEFROST_REAR: {
                Integer v = rawInt(RX_DEFROST, 2);
                return v == null ? null : (v == 1 ? 1 : 0);
            }
            case HVAC_TEMP_SET:
                return decodeTemp(rawInt(RX_TEMP, 1));
            case HVAC_TEMP_SET_PASSENGER:
                return decodeTemp(rawInt(RX_TEMP, 4));
            case HVAC_TEMP_OUTSIDE: {
                Integer v = rawInt(RX_TEMP_OUTSIDE, 0);
                return v != null && v >= 0 && v <= 100 ? v - 40 : null;
            }
            case HVAC_FAN_LEVEL: {
                Integer v = rawInt(RX_BLOWER, 117);
                if (v == null || v < 0 || v > 9) {
                    return null;
                }
                return v <= 1 ? 0 : v - 1;
            }
            case HVAC_AIR_MODE: {
                Integer v = rawInt(RX_DIRECTION, 0);
                return v != null && v >= 1 && v <= 4 ? v - 1 : null;
            }
            case HVAC_SYNC: {
                Integer v = rawInt(RX_SYNC, 0);
                if (v == null) {
                    return null;
                }
                return v == 1 ? 1 : (v == 2 ? 0 : null);
            }
            case HVAC_AIR_CLEANING: {
                Integer v = rawInt(RX_AIR_CLEAN, 0);
                if (v == null || v == 2) {
                    return null;
                }
                return v == 1 ? 1 : 0;
            }
            case SEAT_VENT_DRIVER:
                return decodeSeat(1, true);
            case SEAT_VENT_PASSENGER:
                return decodeSeat(4, true);
            case SEAT_HEAT_DRIVER:
                return decodeSeat(1, false);
            case SEAT_HEAT_PASSENGER:
                return decodeSeat(4, false);
            case STEERING_HEAT: {
                Integer config = rawInt(RX_STEERING_CONFIG, 0);
                if (config != null && config != 1) {
                    return null;
                }
                Integer v = rawInt(RX_STEERING_HEAT, 0);
                return v == null ? null : (v == 1 ? 1 : 0);
            }
            default:
                return null;
        }
    }

    private Integer decodeTemp(Integer raw) {
        if (raw == null) {
            return null;
        }
        if (raw == 1) {
            return profile.hvacTempMinC;
        }
        if (raw == 254) {
            return profile.hvacTempMaxC;
        }
        if (raw >= 6 && raw <= 26) {
            return Math.round(14 + raw / 2.0f);
        }
        return null;
    }

    private Integer decodeSeat(int area, boolean vent) {
        Integer config = rawInt(RX_SEAT_CONFIG, area);
        if (config != null) {
            boolean ventSupported = config >= 3 && config <= 6;
            boolean heatSupported = config == 1 || config == 2 || config == 5 || config == 6;
            if (vent && !ventSupported) {
                return null;
            }
            if (!vent && !heatSupported) {
                return null;
            }
        }
        Integer raw = rawInt(RX_SEAT, area);
        if (raw == null || raw < 2 || raw > 8) {
            return null;
        }
        if (vent) {
            return raw >= 3 && raw <= 5 ? raw - 2 : 0;
        }
        return raw >= 6 ? raw - 5 : 0;
    }

    @Override
    public void write(Context context, SignalId signal, int value, WriteCallback callback) {
        ensureStarted(context);
        if (!isConnected()) {
            callback.onResult(false, "车辆信号尚未接入");
            return;
        }
        worker.execute(() -> {
            try {
                String error = doWrite(signal, value);
                if (error == null) {
                    refreshSnapshot();
                    callback.onResult(true, null);
                } else {
                    callback.onResult(false, error);
                }
            } catch (Throwable e) {
                callback.onResult(false, "空调指令发送失败: " + unwrap(e));
            }
        });
    }

    /** 返回 null 表示已发送；否则为失败原因。写入无异常只表示调用返回，状态以回读为准。 */
    private String doWrite(SignalId signal, int value) throws Exception {
        switch (signal) {
            case HVAC_POWER:
                if (value == 1) {
                    String gate = ignitionGate(false);
                    if (gate != null) {
                        return gate;
                    }
                    return send(TX_AUTO, 0, 1);
                }
                return send(TX_BLOWER, 0, 0);
            case HVAC_COMPRESSOR:
                return send(TX_AC, 0, value == 1 ? 1 : 0);
            case HVAC_CYCLE_INNER:
                return send(TX_CYCLE, 0, value == 1 ? 1 : 0);
            case HVAC_AUTO:
                if (value == 1) {
                    return send(TX_AUTO, 0, 1);
                }
                return "AUTO 独立关闭尚未证实，请用风量或电源关闭";
            case HVAC_DEFROST_FRONT: {
                String gate = ignitionGate(false);
                return gate != null ? gate : send(TX_DEFROST, 1, value == 1 ? 1 : 0);
            }
            case HVAC_DEFROST_REAR: {
                String gate = ignitionGate(true);
                return gate != null ? gate : send(TX_DEFROST, 2, value == 1 ? 1 : 0);
            }
            case HVAC_TEMP_SET:
                return send(TX_TEMP, 1, encodeTemp(value));
            case HVAC_TEMP_SET_PASSENGER:
                return send(TX_TEMP, 4, encodeTemp(value));
            case HVAC_FAN_LEVEL:
                if (value <= 0) {
                    return send(TX_BLOWER, 0, 0);
                }
                return send(TX_BLOWER, 0, Math.min(value, profile.hvacFanMax) + 1);
            case HVAC_AIR_MODE:
                if (value < 0 || value > 3) {
                    return "风向模式超出范围";
                }
                return send(TX_DIRECTION, 0, value + 1);
            case HVAC_SYNC:
                return send(TX_SYNC, 0, value == 1 ? 2 : 1);
            case HVAC_AIR_CLEANING:
                return send(TX_AIR_CLEAN, 0, value == 1 ? 1 : 0);
            case SEAT_VENT_DRIVER:
                return writeSeat(1, true, value);
            case SEAT_VENT_PASSENGER:
                return writeSeat(4, true, value);
            case SEAT_HEAT_DRIVER:
                return writeSeat(1, false, value);
            case SEAT_HEAT_PASSENGER:
                return writeSeat(4, false, value);
            case STEERING_HEAT: {
                Integer config = rawInt(RX_STEERING_CONFIG, 0);
                if (config != null && config != 1) {
                    return "本车未配置方向盘加热";
                }
                return send(TX_STEERING_HEAT, 0, value == 1 ? 1 : 0);
            }
            default:
                return "该信号尚未接入";
        }
    }

    private int encodeTemp(int celsius) {
        int clamped = Math.max(profile.hvacTempMinC,
                Math.min(profile.hvacTempMaxC, celsius));
        return (clamped - 14) * 2;
    }

    private String writeSeat(int area, boolean vent, int level) throws Exception {
        Integer current = rawInt(RX_SEAT, area);
        if (level <= 0) {
            boolean active = current != null
                    && (vent ? (current >= 3 && current <= 5) : current >= 6);
            if (!active) {
                return null;
            }
            return send(TX_SEAT, area, 2);
        }
        int clamped = Math.min(level, profile.seatLevelMax);
        return send(TX_SEAT, area, vent ? clamped + 2 : clamped + 5);
    }

    /**
     * 点火门控：前除雾/开机需 IGN ON 或 started，后除雾需 started。
     * 点火信号读不到时不拦截（避免通道差异误杀），只在已知不满足时拒绝；
     * 实车验收时核对该放宽是否需要收紧。
     */
    private String ignitionGate(boolean needStarted) {
        Integer ignition = rawInt(RX_IGNITION, 0);
        Integer engine = rawInt(RX_ENGINE, 0);
        Integer ss1 = rawInt(RX_STARTSTOP1, 0);
        Integer ss2 = rawInt(RX_STARTSTOP2, 0);
        if (ignition == null && engine == null && ss1 == null && ss2 == null) {
            return null;
        }
        boolean started = (ignition != null && ignition == 5)
                || (engine != null && (engine == 1 || engine == 3))
                || (ss1 != null && (ss1 == 1 || ss1 == 2 || ss1 == 7))
                || (ss2 != null && ss2 == 2);
        if (started) {
            return null;
        }
        if (!needStarted && ignition != null && ignition == 4) {
            return null;
        }
        return needStarted ? "需车辆启动后才能操作" : "需点火开启后才能操作";
    }

    private String send(int txId, int area, int value) throws Exception {
        if (!writableIds.isEmpty() && !writableIds.contains(txId)) {
            return "该功能在本车不可写";
        }
        Object hvac = hvacManager;
        if (hvac == null) {
            return "车辆信号尚未接入";
        }
        hvac.getClass().getMethod("setIntProperty", int.class, int.class, int.class)
                .invoke(hvac, txId, area, value);
        return null;
    }

    private static Throwable unwrap(Throwable e) {
        while (e instanceof InvocationTargetException && e.getCause() != null) {
            e = e.getCause();
        }
        return e;
    }
}
