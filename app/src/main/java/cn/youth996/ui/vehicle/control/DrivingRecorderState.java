/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.vehicle.control;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 行车记录仪状态（凯酷占位）。
 *
 * 原上游对齐比亚迪原车 SystemUI 的广播/系统属性，已移除。
 * 凯酷通道确认前状态恒为 UNKNOWN，状态栏图标保持隐藏；
 * 后续接入时通过 {@link #update(int)} 喂入真实状态即可。
 */
public final class DrivingRecorderState {

    public static final int UNKNOWN = -1;
    public static final int INVALID = 0;
    public static final int RECORDING = 1;
    public static final int STOPPED = 2;
    public static final int ERROR = 3;

    public interface Listener {
        void onDrivingRecorderStateChanged(int state);
    }

    private static final Set<Listener> LISTENERS =
            Collections.newSetFromMap(new WeakHashMap<>());
    private static volatile int state = UNKNOWN;

    private DrivingRecorderState() {
    }

    public static void init(Context context) {
        // 信号未接入：不注册任何广播，保持 UNKNOWN
    }

    public static int get() {
        return state;
    }

    public static void update(int value) {
        apply(value);
    }

    public static void addListener(Listener listener) {
        if (listener == null) {
            return;
        }
        LISTENERS.add(listener);
        int current = state;
        if (current != UNKNOWN) {
            listener.onDrivingRecorderStateChanged(current);
        }
    }

    public static void removeListener(Listener listener) {
        LISTENERS.remove(listener);
    }

    private static void apply(int value) {
        if (value < INVALID || value > ERROR || value == state) {
            return;
        }
        state = value;
        for (Listener listener : new ArrayList<>(LISTENERS)) {
            listener.onDrivingRecorderStateChanged(value);
        }
    }
}
