/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.vehicle.control;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import java.util.EnumMap;
import java.util.Map;

import cn.youth996.ui.vehicle.api.SignalId;
import cn.youth996.ui.vehicle.api.VehicleProfile;
import cn.youth996.ui.vehicle.api.VehicleStates;
import cn.youth996.ui.vehicle.protocol.CameraProtocol;
import cn.youth996.ui.vehicle.protocol.ProfileRegistry;
import cn.youth996.ui.vehicle.protocol.VehicleProtocol;

/**
 * 车控层：UI 与自动化唯一的车辆入口。
 *
 * 职责：
 * - 持有协议实现与车型档案，对 UI 暴露类型化状态快照与控制命令；
 * - 业务语义：开关取反、座椅档位循环、温度/风量按档案范围钳制、
 *   能力校验（档案不支持的信号直接失败，不下发）；
 * - 不认识协议细节（属性 ID/原始值换算在协议层），不认识 UI 控件。
 *
 * UI 只依赖本类 + vehicle.api；换车型只换档案与协议实现。
 */
public final class VehicleController {

    public interface ResultCallback {
        void onResult(boolean success, String message);
    }

    public interface ValueCallback {
        void onResult(boolean success, int value, String message);
    }

    public interface ValuesCallback {
        void onResult(boolean success, Map<SignalId, Integer> values);
    }

    public interface HvacCallback {
        void onResult(boolean success, String message, VehicleStates.HvacState state);
    }

    public interface DriveCallback {
        void onResult(boolean success, VehicleStates.DriveState state);
    }

    public interface BodyCallback {
        void onResult(boolean success, VehicleStates.BodyState state);
    }

    public interface SeatCallback {
        void onResult(boolean success, VehicleStates.SeatState state);
    }

    public interface AdasCallback {
        void onResult(boolean success, VehicleStates.AdasState state);
    }

    private static VehicleController instance;

    public static synchronized VehicleController get(Context context) {
        if (instance == null) {
            instance = new VehicleController(
                    ProfileRegistry.createProtocol(context.getApplicationContext()));
        }
        return instance;
    }

    /** 测试/装配用：注入协议实现 */
    static synchronized void setProtocolForTest(VehicleProtocol protocol) {
        instance = new VehicleController(protocol);
    }

    private final VehicleProtocol protocol;
    private final Handler main = new Handler(Looper.getMainLooper());
    /** 温度写入节流（原厂 700ms）：窗口内多次加减只下发最后一次 */
    private static final long TEMP_WRITE_THROTTLE_MS = 700L;
    private final Map<SignalId, Long> lastTempWriteAt = new EnumMap<>(SignalId.class);
    private final Map<SignalId, Runnable> pendingTempWrites = new EnumMap<>(SignalId.class);
    private volatile VehicleStates.HvacState lastHvac;

    private VehicleController(VehicleProtocol protocol) {
        this.protocol = protocol;
    }

    public DiagnosticSession openDiagnostics(Context context) {
        return new DiagnosticSession(context.getApplicationContext(), protocol);
    }

    public VehicleProfile profile() {
        return protocol.profile();
    }

    public boolean isConnected() {
        return protocol.isConnected();
    }

    public void ensureStarted(Context context) {
        protocol.ensureStarted(context);
    }

    public void onScreenWake() {
        protocol.onScreenWake();
    }

    /** 最近一次空调快照；未接通/未读到时为 null */
    public VehicleStates.HvacState lastHvacState() {
        VehicleStates.HvacState state = lastHvac;
        return state != null ? state.copy() : null;
    }

    // ==================== 通用信号读写（能力校验后透传协议层） ====================

    public void readSignal(Context context, SignalId signal, ValueCallback callback) {
        if (!profile().canRead(signal)) {
            main.post(() -> callback.onResult(false, -1, "当前车型不支持该信号"));
            return;
        }
        protocol.read(context, new SignalId[]{signal}, (success, values) -> {
            Integer value = values != null ? values.get(signal) : null;
            if (success && value != null) {
                callback.onResult(true, value, null);
            } else {
                callback.onResult(false, -1, notConnectedMessage());
            }
        });
    }

    public void readSignals(Context context, SignalId[] signals, ValuesCallback callback) {
        protocol.read(context, signals, callback::onResult);
    }

    public void writeSignal(Context context, SignalId signal, int value,
                            ResultCallback callback) {
        if (!profile().canWrite(signal)) {
            main.post(() -> callback.onResult(false, "当前车型不支持该控制"));
            return;
        }
        int clamped = clampForWrite(signal, value);
        if (signal == SignalId.HVAC_TEMP_SET
                || signal == SignalId.HVAC_TEMP_SET_PASSENGER) {
            writeTempThrottled(context, signal, clamped, callback);
            return;
        }
        protocol.write(context, signal, clamped, callback::onResult);
    }

    private void writeTempThrottled(Context context, SignalId signal, int value,
                                    ResultCallback callback) {
        long now = android.os.SystemClock.elapsedRealtime();
        long last = lastTempWriteAt.containsKey(signal) ? lastTempWriteAt.get(signal) : 0L;
        Runnable pending = pendingTempWrites.remove(signal);
        if (pending != null) {
            main.removeCallbacks(pending);
        }
        long delay = TEMP_WRITE_THROTTLE_MS - (now - last);
        if (delay <= 0) {
            lastTempWriteAt.put(signal, now);
            protocol.write(context, signal, value, callback::onResult);
            return;
        }
        Runnable send = () -> {
            pendingTempWrites.remove(signal);
            lastTempWriteAt.put(signal, android.os.SystemClock.elapsedRealtime());
            protocol.write(context, signal, value, callback::onResult);
        };
        pendingTempWrites.put(signal, send);
        main.postDelayed(send, delay);
    }

    /** 开关取反：读当前值后写反值；读不到时失败，不猜状态 */
    public void toggleSignal(Context context, SignalId signal, ResultCallback callback) {
        readSignal(context, signal, (success, value, message) -> {
            if (!success) {
                callback.onResult(false, message);
                return;
            }
            writeSignal(context, signal, value != 0 ? 0 : 1, callback);
        });
    }

    /** 档位循环：0 -> 1 -> ... -> max -> 0（max 取档案座椅档位数） */
    public void cycleLevelSignal(Context context, SignalId signal, ResultCallback callback) {
        readSignal(context, signal, (success, value, message) -> {
            if (!success) {
                callback.onResult(false, message);
                return;
            }
            int max = profile().seatLevelMax;
            int next = value < 0 || value >= max ? 0 : value + 1;
            writeSignal(context, signal, next, callback);
        });
    }

    private int clampForWrite(SignalId signal, int value) {
        VehicleProfile profile = profile();
        switch (signal) {
            case HVAC_TEMP_SET:
            case HVAC_TEMP_SET_PASSENGER:
                return clamp(value, profile.hvacTempMinC, profile.hvacTempMaxC);
            case HVAC_FAN_LEVEL:
                return clamp(value, 0, profile.hvacFanMax);
            case HVAC_AIR_MODE:
                return clamp(value, 0, Math.max(0, profile.hvacAirModeCount - 1));
            case SEAT_VENT_DRIVER:
            case SEAT_VENT_PASSENGER:
            case SEAT_HEAT_DRIVER:
            case SEAT_HEAT_PASSENGER:
                return clamp(value, 0, profile.seatLevelMax);
            default:
                return value;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private String notConnectedMessage() {
        return isConnected() ? "车辆信号读取失败" : "车辆信号尚未接入";
    }

    // ==================== 类型化快照 ====================

    public void requestHvacState(Context context, HvacCallback callback) {
        SignalId[] signals = {
                SignalId.HVAC_POWER, SignalId.HVAC_COMPRESSOR, SignalId.HVAC_TEMP_SET,
                SignalId.HVAC_TEMP_OUTSIDE, SignalId.HVAC_FAN_LEVEL, SignalId.HVAC_AIR_MODE,
                SignalId.HVAC_CYCLE_INNER, SignalId.HVAC_DEFROST_FRONT,
                SignalId.HVAC_DEFROST_REAR, SignalId.HVAC_AUTO, SignalId.HVAC_SYNC,
                SignalId.HVAC_TEMP_SET_PASSENGER, SignalId.HVAC_AIR_CLEANING
        };
        protocol.read(context, signals, (success, values) -> {
            VehicleStates.HvacState state = new VehicleStates.HvacState();
            if (success && values != null) {
                state.power = valueOr(values, SignalId.HVAC_POWER);
                state.compressor = valueOr(values, SignalId.HVAC_COMPRESSOR);
                state.tempSet = valueOr(values, SignalId.HVAC_TEMP_SET);
                state.tempOutside = valueOr(values, SignalId.HVAC_TEMP_OUTSIDE);
                state.fanLevel = valueOr(values, SignalId.HVAC_FAN_LEVEL);
                state.airMode = valueOr(values, SignalId.HVAC_AIR_MODE);
                state.cycleInner = valueOr(values, SignalId.HVAC_CYCLE_INNER);
                state.defrostFront = valueOr(values, SignalId.HVAC_DEFROST_FRONT);
                state.defrostRear = valueOr(values, SignalId.HVAC_DEFROST_REAR);
                state.auto = valueOr(values, SignalId.HVAC_AUTO);
                state.sync = valueOr(values, SignalId.HVAC_SYNC);
                state.tempSetPassenger = valueOr(values, SignalId.HVAC_TEMP_SET_PASSENGER);
                state.airCleaning = valueOr(values, SignalId.HVAC_AIR_CLEANING);
                lastHvac = state.copy();
            }
            callback.onResult(success, success ? null : notConnectedMessage(), state);
        });
    }

    public void requestDriveState(Context context, DriveCallback callback) {
        SignalId[] signals = {
                SignalId.GEAR, SignalId.ENERGY_PERCENT, SignalId.ENERGY_RANGE_KM,
                SignalId.TIRE_FL, SignalId.TIRE_FR, SignalId.TIRE_RL, SignalId.TIRE_RR,
                SignalId.DOOR_LOCK_ALL
        };
        protocol.read(context, signals, (success, values) -> {
            VehicleStates.DriveState state = new VehicleStates.DriveState();
            if (success && values != null) {
                state.gear = valueOr(values, SignalId.GEAR);
                state.energyPercent = valueOr(values, SignalId.ENERGY_PERCENT);
                state.energyRangeKm = valueOr(values, SignalId.ENERGY_RANGE_KM);
                state.tireFl = valueOr(values, SignalId.TIRE_FL);
                state.tireFr = valueOr(values, SignalId.TIRE_FR);
                state.tireRl = valueOr(values, SignalId.TIRE_RL);
                state.tireRr = valueOr(values, SignalId.TIRE_RR);
                state.doorLocked = valueOr(values, SignalId.DOOR_LOCK_ALL);
            }
            callback.onResult(success, state);
        });
    }

    public void requestBodyState(Context context, BodyCallback callback) {
        SignalId[] signals = {
                SignalId.WINDOW_FL, SignalId.WINDOW_FR, SignalId.WINDOW_RL, SignalId.WINDOW_RR,
                SignalId.DOOR_FL, SignalId.DOOR_FR, SignalId.DOOR_RL, SignalId.DOOR_RR,
                SignalId.TRUNK_OPEN, SignalId.SUNROOF, SignalId.SUNSHADE,
                SignalId.LIGHT_LOW_BEAM, SignalId.LIGHT_HIGH_BEAM, SignalId.LIGHT_DRL,
                SignalId.LIGHT_TURN
        };
        protocol.read(context, signals, (success, values) -> {
            VehicleStates.BodyState state = new VehicleStates.BodyState();
            if (success && values != null) {
                state.windowFl = valueOr(values, SignalId.WINDOW_FL);
                state.windowFr = valueOr(values, SignalId.WINDOW_FR);
                state.windowRl = valueOr(values, SignalId.WINDOW_RL);
                state.windowRr = valueOr(values, SignalId.WINDOW_RR);
                state.doorFl = valueOr(values, SignalId.DOOR_FL);
                state.doorFr = valueOr(values, SignalId.DOOR_FR);
                state.doorRl = valueOr(values, SignalId.DOOR_RL);
                state.doorRr = valueOr(values, SignalId.DOOR_RR);
                state.trunkOpen = valueOr(values, SignalId.TRUNK_OPEN);
                state.sunroof = valueOr(values, SignalId.SUNROOF);
                state.sunshade = valueOr(values, SignalId.SUNSHADE);
                state.lightLowBeam = valueOr(values, SignalId.LIGHT_LOW_BEAM);
                state.lightHighBeam = valueOr(values, SignalId.LIGHT_HIGH_BEAM);
                state.lightDrl = valueOr(values, SignalId.LIGHT_DRL);
                state.lightTurn = valueOr(values, SignalId.LIGHT_TURN);
            }
            callback.onResult(success, state);
        });
    }

    public void requestSeatState(Context context, SeatCallback callback) {
        SignalId[] signals = {
                SignalId.SEAT_VENT_DRIVER, SignalId.SEAT_VENT_PASSENGER,
                SignalId.SEAT_HEAT_DRIVER, SignalId.SEAT_HEAT_PASSENGER,
                SignalId.STEERING_HEAT
        };
        protocol.read(context, signals, (success, values) -> {
            VehicleStates.SeatState state = new VehicleStates.SeatState();
            if (success && values != null) {
                state.ventDriver = valueOr(values, SignalId.SEAT_VENT_DRIVER);
                state.ventPassenger = valueOr(values, SignalId.SEAT_VENT_PASSENGER);
                state.heatDriver = valueOr(values, SignalId.SEAT_HEAT_DRIVER);
                state.heatPassenger = valueOr(values, SignalId.SEAT_HEAT_PASSENGER);
                state.steeringHeat = valueOr(values, SignalId.STEERING_HEAT);
            }
            callback.onResult(success, state);
        });
    }

    public void requestAdasState(Context context, AdasCallback callback) {
        // ADAS 信号待各车型确认，当前恒不可用
        main.post(() -> callback.onResult(false, new VehicleStates.AdasState()));
    }

    private static int valueOr(Map<SignalId, Integer> values, SignalId signal) {
        Integer value = values.get(signal);
        return value != null ? value : -1;
    }

    // ==================== 类型化命令 ====================

    /** 空调命令：写信号后回读快照，UI 以回读为准刷新 */
    public void setHvac(Context context, SignalId signal, int value, HvacCallback callback) {
        writeSignal(context, signal, value, (success, message) -> {
            if (!success) {
                VehicleStates.HvacState state = lastHvacState();
                callback.onResult(false, message,
                        state != null ? state : new VehicleStates.HvacState());
                return;
            }
            requestHvacState(context, callback);
        });
    }

    public void setDoorLocked(Context context, boolean locked, ResultCallback callback) {
        writeSignal(context, SignalId.DOOR_LOCK_ALL, locked ? 1 : 0, callback);
    }

    public void setTrunkOpen(Context context, boolean open, ResultCallback callback) {
        writeSignal(context, SignalId.TRUNK_OPEN, open ? 1 : 0, callback);
    }

    /** 全车窗开度（百分比）；档案不支持车窗写时失败 */
    public void setAllWindows(Context context, int percent, ResultCallback callback) {
        SignalId[] windows = {
                SignalId.WINDOW_FL, SignalId.WINDOW_FR, SignalId.WINDOW_RL, SignalId.WINDOW_RR
        };
        setWindowsAt(context, windows, 0, clamp(percent, 0, 100), callback);
    }

    private void setWindowsAt(Context context, SignalId[] windows, int index, int percent,
                              ResultCallback callback) {
        if (index >= windows.length) {
            callback.onResult(true, null);
            return;
        }
        writeSignal(context, windows[index], percent, (success, message) -> {
            if (!success) {
                callback.onResult(false, message);
                return;
            }
            setWindowsAt(context, windows, index + 1, percent, callback);
        });
    }

    /** 直连摄像头取流；当前车型协议不支持时明确失败 */
    public void startCamera(Context context, int width, int height, ResultCallback callback) {
        if (protocol instanceof CameraProtocol) {
            ((CameraProtocol) protocol).startCamera(context, width, height, callback::onResult);
        } else {
            main.post(() -> callback.onResult(false, "当前车型不支持直连取流"));
        }
    }

    public void stopCamera(Context context, ResultCallback callback) {
        if (protocol instanceof CameraProtocol) {
            ((CameraProtocol) protocol).stopCamera(context, callback::onResult);
        } else {
            main.post(() -> callback.onResult(true, null));
        }
    }

    /** 打开原厂空调界面；档案未声明入口时返回 false，UI 保持桌面面板 */
    public boolean openFactoryHvac(Context context) {
        return launchPackage(context, profile().factoryHvacPackage);
    }

    /** 打开原厂设置；档案未声明时回退系统设置入口 */
    public boolean openFactorySettings(Context context) {
        if (launchPackage(context, profile().factorySettingsPackage)) {
            return true;
        }
        try {
            Intent intent = new Intent(android.provider.Settings.ACTION_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** 唤醒原厂语音助手；档案未声明入口时返回 false，不发未知广播 */
    public boolean wakeVoiceAssistant(Context context) {
        String entry = profile().factoryVoiceEntry;
        if (entry == null || entry.isEmpty()) {
            return false;
        }
        // 入口形式（广播 action / 组件）待各车型实车确认后在协议层实现
        return false;
    }

    private boolean launchPackage(Context context, String pkg) {
        if (pkg == null || pkg.isEmpty()) {
            return false;
        }
        try {
            Intent intent = context.getPackageManager().getLaunchIntentForPackage(pkg);
            if (intent == null) {
                return false;
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
