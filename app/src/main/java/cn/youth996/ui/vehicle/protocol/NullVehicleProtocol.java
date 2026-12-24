/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.vehicle.protocol;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.Collections;

import cn.youth996.ui.vehicle.api.SignalId;
import cn.youth996.ui.vehicle.api.VehicleProfile;

/**
 * 未接通协议：车型档案已知、通道尚未接入时的占位实现。
 * 读取恒不可用、写入恒失败，上层据此隐藏/提示，绝不造假数据。
 * 真实通道（VHAL 等）接入后替换本实现即可，上层代码不动。
 */
public final class NullVehicleProtocol implements VehicleProtocol {

    public static final String MSG_NOT_CONNECTED = "车辆信号尚未接入";

    private final VehicleProfile profile;
    private final Handler main = new Handler(Looper.getMainLooper());

    public NullVehicleProtocol(VehicleProfile profile) {
        this.profile = profile;
    }

    @Override
    public VehicleProfile profile() {
        return profile;
    }

    @Override
    public boolean isConnected() {
        return false;
    }

    @Override
    public void ensureStarted(Context context) {
    }

    @Override
    public void onScreenWake() {
    }

    @Override
    public void read(Context context, SignalId[] signals, ReadCallback callback) {
        main.post(() -> callback.onResult(false, Collections.emptyMap()));
    }

    @Override
    public void write(Context context, SignalId signal, int value, WriteCallback callback) {
        main.post(() -> callback.onResult(false, MSG_NOT_CONNECTED));
    }
}
