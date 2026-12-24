/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.core;

import android.content.Context;
import android.util.Log;

/**
 * 原厂 360 视角切换（凯酷占位）。
 *
 * 原上游通过比亚迪 360 服务的 Messenger 切视角，已移除。
 * 凯酷原厂 360 的服务/协议待实车确认，确认前所有指令为空操作，
 * 转向小窗默认关闭，不影响原厂倒车/360 全屏显示。
 */
public final class AvcViewSwitcher {

    private static final String TAG = "AvcViewSwitcher";

    /** 拉起原厂 360（协议待确认） */
    public static final int MSG_SHOW = 51;
    /** 退出原厂 360（协议待确认） */
    public static final int MSG_EXIT = 52;

    private static AvcViewSwitcher sInstance;

    public static synchronized AvcViewSwitcher get() {
        if (sInstance == null) {
            sInstance = new AvcViewSwitcher();
        }
        return sInstance;
    }

    private AvcViewSwitcher() {
    }

    public void switchTo(Context context, boolean right) {
        Log.d(TAG, "凯酷 360 视角切换尚未接入");
    }

    public void sendCommand(Context context, int what) {
        Log.d(TAG, "凯酷 360 指令尚未接入: " + what);
    }

    void cancelPendingShow() {
    }
}
