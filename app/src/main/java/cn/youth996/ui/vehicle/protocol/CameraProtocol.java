/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.vehicle.protocol;

import android.content.Context;

/**
 * 可选摄像头通道（协议层能力）：车型支持直连取流时由协议实现，
 * 不支持时车控层明确失败，UI 回退虚拟屏/原厂影像方案。
 */
public interface CameraProtocol {

    void startCamera(Context context, int width, int height,
                     VehicleProtocol.WriteCallback callback);

    void stopCamera(Context context, VehicleProtocol.WriteCallback callback);
}
