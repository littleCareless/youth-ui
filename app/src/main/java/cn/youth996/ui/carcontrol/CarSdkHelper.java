/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.carcontrol;

import android.content.Context;

/**
 * 凯酷原厂服务直读（占位）。
 *
 * 原上游实现直调比亚迪隐藏 SDK，已整体移除。凯酷对应信号接入前，
 * 这里始终返回“不可用”，状态栏据此隐藏相关图标。
 */
public final class CarSdkHelper {

    private CarSdkHelper() {
    }

    /** 行车记录仪状态：凯酷通道待确认，返回 UNKNOWN（图标隐藏） */
    public static int readDrivingRecorderState(Context context) {
        return DrivingRecorderState.UNKNOWN;
    }

    /** 中控门锁：未接入，返回错误码 */
    public static int setDoorLock(Context context, boolean locked) {
        return Integer.MIN_VALUE;
    }
}
