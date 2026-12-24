/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.vehicle.protocol;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import cn.youth996.ui.vehicle.api.VehicleProfile;
import cn.youth996.ui.vehicle.protocol.hk.Dl3cHvacProtocol;
import cn.youth996.ui.vehicle.protocol.hk.HkProfiles;

/**
 * 车型识别与协议装配（协议层入口）。
 *
 * 识别依据将来来自车机指纹（Build.MODEL/DEVICE、系统属性、VHAL 属性集），
 * 逐车型实车确认后往这里加规则；识别不到时用通用档案 + 未接通协议，
 * UI 按能力降级显示，不猜车型、不造假。
 */
public final class ProfileRegistry {

    private static final String TAG = "ProfileRegistry";

    private ProfileRegistry() {
    }

    /** 识别当前车型档案。当前只有凯酷一份实车档案，默认返回它并记录指纹待对齐。 */
    public static VehicleProfile detectProfile(Context context) {
        // TODO(实车): 用 Build.MODEL/DEVICE 与系统属性指纹区分凯酷/其他现代起亚车型，
        // 指纹确认前不写死匹配规则，避免误判其他车型。
        Log.i(TAG, "head unit fingerprint model=" + Build.MODEL
                + " device=" + Build.DEVICE + " product=" + Build.PRODUCT);
        return HkProfiles.kiaK5Dl3Cn2021();
    }

    /** 按档案装配协议实现。凯酷 DL3C 已接 CarEx 空调通道，其余车型未接通占位。 */
    public static VehicleProtocol createProtocol(Context context) {
        VehicleProfile profile = detectProfile(context);
        if ("kia-k5-dl3-2021-cn".equals(profile.id)) {
            return new Dl3cHvacProtocol(profile);
        }
        return new NullVehicleProtocol(profile);
    }
}
