/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.carcontrol;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.Collections;
import java.util.Map;

/**
 * 凯酷（K5）车辆信号桥。
 *
 * 当前阶段只保留 UI 依赖的接口，信号尚未接入：所有读取返回“不可用”
 * （数值 -1），所有控制返回失败，界面据此隐藏或保持占位，绝不造假数据。
 *
 * 后续接入顺序（见仓库 README 的适配路线）：
 *   1. 空调只读：VHAL vendor 属性 RX 回读（hm-protocol-docs f13_hvac/f118）
 *   2. 胎压 / 挡位 / 油量 / 续航只读
 *   3. 空调控制：VHAL vendor 属性 TX 写入，逐项实车验证后开放
 */
public final class VehicleBridge {

    /** 信号未接入时的统一提示 */
    public static final String MSG_NOT_CONNECTED = "凯酷车辆信号尚未接入";

    private static VehicleBridge sInstance;

    public static synchronized VehicleBridge get() {
        if (sInstance == null) {
            sInstance = new VehicleBridge();
        }
        return sInstance;
    }

    /** 空调状态快照，-1 表示尚未接入 / 该信号不可用 */
    public static final class AcState {
        public int power = -1;
        /** 设定温度（℃ 整数），凯酷无车内实际温度属性 */
        public int temp = -1;
        public int wind = -1;
        public int mode = -1;
        public int cycle = -1;
        public int frontDefrost = -1;
        public int rearDefrost = -1;

        AcState copy() {
            AcState copy = new AcState();
            copy.power = power;
            copy.temp = temp;
            copy.wind = wind;
            copy.mode = mode;
            copy.cycle = cycle;
            copy.frontDefrost = frontDefrost;
            copy.rearDefrost = rearDefrost;
            return copy;
        }
    }

    /** 车辆状态快照（燃油车）：挡位 / 油量 / 续航 / 胎压 / 门锁，-1 表示不可用 */
    public static final class VehicleState {
        /** 桌面档位下标：0=P 1=R 2=N 3=D，-1 不可用 */
        public int gear = -1;
        public int fuelPercent = -1;
        public int fuelRange = -1;
        /** 胎压 kPa，-1 不可用；顺序：左前、右前、左后、右后 */
        public int tpFl = -1;
        public int tpFr = -1;
        public int tpRl = -1;
        public int tpRr = -1;
        /** 1=已上锁 0=已解锁 -1=不可用 */
        public int lock = -1;
    }

    public interface VehicleStateCallback {
        void onResult(boolean success, VehicleState state);
    }

    /** 驾驶辅助状态快照，-1 表示不可用（凯酷信号待确认） */
    public static final class AdasState {
        public int lksMode = -1;
        public int lksSensitivity = -1;
        public int ldswType = -1;
        public int tja = -1;
        public int lkaControl = -1;
        public int accMode = -1;
        public int leftLine = -1;
        public int rightLine = -1;
        public int hasLks = -1;
        public int hasAcc = -1;
        public int hasTja = -1;

        /** 车道保持类功能是否激活：1=激活 0=退出 -1=无法判断 */
        public int lccActive() {
            return -1;
        }
    }

    public interface AdasStateCallback {
        void onResult(boolean success, AdasState state);
    }

    public interface StateCallback {
        void onResult(boolean success, String message, AcState state);
    }

    public interface SimpleCommandCallback {
        void onResult(boolean success, String message);
    }

    public interface CommandCallback {
        void onResult(boolean success, String message, AcState state);
    }

    public interface FeatureValueCallback {
        void onResult(boolean success, int value, String message);
    }

    public interface FeatureValuesCallback {
        void onResult(boolean success, Map<String, Integer> values);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile AcState lastState;

    private VehicleBridge() {
    }

    /** 车辆信号通道是否已接入。未接入时 UI 应降频/跳过轮询，避免弱芯片无谓唤醒。 */
    public boolean isConnected() {
        return false;
    }

    /** 最近一次已知的空调状态；信号未接入时返回 null */
    public AcState getLastState() {
        AcState state = lastState;
        return state != null ? state.copy() : null;
    }

    /** 预热车辆通道；信号未接入时为空操作 */
    public void ensureStarted(Context context) {
    }

    public void onScreenWake() {
    }

    /** 全车窗控制占位；凯酷车窗信号待确认，暂不可用 */
    public void controlAllWindows(Context context, final int[] values,
                                  final SimpleCommandCallback callback) {
        fail(callback);
    }

    /** 转向影像取流；凯酷 360 通道待确认，暂不可用 */
    public void startCamera(Context context, final int width, final int height,
                            final SimpleCommandCallback callback) {
        fail(callback);
    }

    public void stopCamera(Context context, final SimpleCommandCallback callback) {
        if (callback != null) {
            main.post(() -> callback.onResult(false, MSG_NOT_CONNECTED));
        }
    }

    /** 读取单个车辆信号，失败时 value 为 -1 */
    public void getFeature(Context context, final String featureName,
                           final FeatureValueCallback callback) {
        main.post(() -> callback.onResult(false, -1, MSG_NOT_CONNECTED));
    }

    public void getFeatures(Context context, final String[] featureNames,
                            final FeatureValuesCallback callback) {
        main.post(() -> callback.onResult(false, Collections.emptyMap()));
    }

    public void setFeature(Context context, final String featureName, final int value,
                           final SimpleCommandCallback callback) {
        fail(callback);
    }

    public void toggleFeature(Context context, final String stateFeature,
                              final String cmdFeature, final int fallbackValue,
                              final SimpleCommandCallback callback) {
        fail(callback);
    }

    public void requestState(Context context, StateCallback callback) {
        main.post(() -> callback.onResult(false, MSG_NOT_CONNECTED, new AcState()));
    }

    public void requestVehicleState(Context context, VehicleStateCallback callback) {
        main.post(() -> callback.onResult(false, new VehicleState()));
    }

    public void requestAdasState(Context context, AdasStateCallback callback) {
        main.post(() -> callback.onResult(false, new AdasState()));
    }

    public void setDoorLock(Context context, boolean locked, SimpleCommandCallback callback) {
        fail(callback);
    }

    public void controlTrunk(Context context, boolean open, SimpleCommandCallback callback) {
        fail(callback);
    }

    /** 空调快捷控制（key/value 语义由 UI 层定义，接入时在此翻译为 VHAL TX 属性） */
    public void setValue(Context context, String key, int value, CommandCallback callback) {
        main.post(() -> callback.onResult(false, MSG_NOT_CONNECTED, new AcState()));
    }

    private void fail(SimpleCommandCallback callback) {
        if (callback != null) {
            main.post(() -> callback.onResult(false, MSG_NOT_CONNECTED));
        }
    }
}
