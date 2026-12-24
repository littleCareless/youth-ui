/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.carcontrol;

import android.content.Context;
import android.util.Log;

/**
 * 车辆控制辅助（凯酷占位）。
 *
 * 原上游通过无障碍点击比亚迪空调应用实现控制，已移除。
 * 凯酷空调控制将走 VHAL vendor 属性（见 {@link VehicleBridge}），
 * 接入前所有控制返回失败，不模拟点击、不造假状态。
 */
public class CarControlHelper {
    private static final String TAG = "CarControlHelper";
    private static CarControlHelper instance;

    public interface CarControlListener {
        void onAcStateChanged(boolean isOn, int temperature, int windLevel);
        void onLightStateChanged(int lightType, boolean isOn);
        void onDoorStateChanged(int doorType, boolean isLocked);
        void onCarControlResult(boolean success, String message);
    }

    private CarControlListener listener;

    private CarControlHelper(Context context) {
    }

    public static synchronized CarControlHelper getInstance(Context context) {
        if (instance == null) {
            instance = new CarControlHelper(context);
        }
        return instance;
    }

    /**
     * 打开原车空调界面。
     * 凯酷原厂空调应用的包名/入口待实车确认，确认前返回 false，
     * UI 保持在桌面空调面板（只读占位）而不是跳到未知界面。
     */
    public static boolean openOriginalAcInterface(Context context) {
        Log.i(TAG, "凯酷原厂空调入口尚未确认");
        return false;
    }

    public void setListener(CarControlListener listener) {
        this.listener = listener;
    }

    public boolean isAccessibilityServiceEnabled() {
        return false;
    }

    public boolean toggleAcPower() {
        return fail();
    }

    public boolean adjustTemperature(boolean increase) {
        return fail();
    }

    public boolean adjustWindLevel(boolean increase) {
        return fail();
    }

    public boolean controlLight(int lightType, boolean enable) {
        return fail();
    }

    public boolean controlDoorLock(int doorType, boolean lock) {
        return fail();
    }

    public boolean controlDefrost(int area, boolean enable) {
        return fail();
    }

    public boolean controlWindDirection(int mode) {
        return fail();
    }

    private boolean fail() {
        if (listener != null) {
            listener.onCarControlResult(false, VehicleBridge.MSG_NOT_CONNECTED);
        }
        return false;
    }
}
