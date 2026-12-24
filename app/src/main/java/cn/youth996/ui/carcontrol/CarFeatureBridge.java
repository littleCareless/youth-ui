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

/**
 * 凯酷车辆特性桥（占位）。
 *
 * 原上游实现走比亚迪 BYDAutoManager，已整体移除。凯酷的信号通道是
 * VHAL vendor 属性，接入后由 {@link VehicleBridge} 统一承载；
 * 本类暂时保留接口并始终报告不可用，调用方据此走失败提示，不造假。
 */
public final class CarFeatureBridge {

    public interface ResultCallback {
        void onResult(boolean success, String message);
    }

    public interface ValueCallback {
        void onResult(boolean success, int value);
    }

    private static CarFeatureBridge sInstance;

    public static synchronized CarFeatureBridge get() {
        if (sInstance == null) {
            sInstance = new CarFeatureBridge();
        }
        return sInstance;
    }

    private final Handler main = new Handler(Looper.getMainLooper());

    private CarFeatureBridge() {
    }

    public void refreshConnection(Context context) {
    }

    public void checkAvailable(Context context, java.util.function.Consumer<Boolean> callback) {
        main.post(() -> callback.accept(false));
    }

    public void setFeature(Context context, String featureName, int value,
                           ResultCallback callback) {
        main.post(() -> callback.onResult(false, VehicleBridge.MSG_NOT_CONNECTED));
    }

    public void getFeature(Context context, String featureName, ValueCallback callback) {
        main.post(() -> callback.onResult(false, -1));
    }

    public void toggle(Context context, String stateFeature, String cmdFeature,
                       int fallbackValue, ResultCallback callback) {
        main.post(() -> callback.onResult(false, VehicleBridge.MSG_NOT_CONNECTED));
    }

    public void setAllWindows(Context context, int[] values, ResultCallback callback) {
        main.post(() -> callback.onResult(false, VehicleBridge.MSG_NOT_CONNECTED));
    }

    public void controlTrunk(Context context, boolean open, ResultCallback callback) {
        main.post(() -> callback.onResult(false, VehicleBridge.MSG_NOT_CONNECTED));
    }
}
