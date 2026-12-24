/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.vehicle.protocol;

import android.content.Context;

import java.util.Map;

import cn.youth996.ui.vehicle.api.SignalId;
import cn.youth996.ui.vehicle.api.VehicleProfile;

/**
 * 协议层接口：把领域信号翻译到具体车机通道（VHAL vendor 属性、
 * 原厂服务、广播等），并把原始值归一化回领域语义（见 SignalId）。
 *
 * 职责边界：
 * - 只做「信号 <-> 通道」的翻译与原始值换算（量程、反向、枚举对齐）；
 * - 不做业务判断（开关取反、档位循环、确认弹窗都在车控层/UI）；
 * - 不认识 UI。新增车型/通道 = 新增实现或映射表，上层不动。
 */
public interface VehicleProtocol {

    default void appendDiagnostics(Map<String, String> out) {
        out.put("空调服务", "不支持");
    }

    interface ReadCallback {
        /** values 只包含成功读到的信号；success=false 表示通道不可用 */
        void onResult(boolean success, Map<SignalId, Integer> values);
    }

    interface WriteCallback {
        void onResult(boolean success, String message);
    }

    /** 本协议服务的车型档案 */
    VehicleProfile profile();

    /** 通道是否已接通（信号可读可写）。未接通时上层降频/隐藏，不造假。 */
    boolean isConnected();

    /** 预热通道（绑定服务、订阅等）；无通道时为空操作 */
    void ensureStarted(Context context);

    /** 息屏唤醒后通道自检/重连 */
    void onScreenWake();

    /** 批量读信号（归一化值） */
    void read(Context context, SignalId[] signals, ReadCallback callback);

    /** 写单个信号（归一化值） */
    void write(Context context, SignalId signal, int value, WriteCallback callback);
}
