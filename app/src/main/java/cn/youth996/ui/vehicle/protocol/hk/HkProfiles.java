/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.vehicle.protocol.hk;

import cn.youth996.ui.vehicle.api.KeySignal;
import cn.youth996.ui.vehicle.api.SignalId;
import cn.youth996.ui.vehicle.api.VehicleProfile;

/**
 * 现代/起亚车型档案库。
 *
 * 新增车型：在这里加一份档案（能力与范围），在协议映射里补信号通道，
 * UI/车控层零改动。档案里的可读/可写只声明「该车型计划支持」，
 * 实际是否接通由协议实现 isConnected() 决定。
 */
public final class HkProfiles {

    private HkProfiles() {
    }

    /** 悦达起亚 K5 凯酷 380T GT-Line 焕新版 2021款（DL3，G4NN，Android 9） */
    public static VehicleProfile kiaK5Dl3Cn2021() {
        return new VehicleProfile.Builder("kia-k5-dl3-2021-cn")
                .brand(VehicleProfile.Brand.KIA)
                .displayName("悦达起亚 K5 凯酷 2021款")
                .energyType(VehicleProfile.EnergyType.FUEL)
                // 凯酷设定温度 17-27℃（另有 LO/HI，接入时在协议层换算）
                .hvacTempRangeC(17, 27)
                .hvacFanMax(8)
                .hvacAirModeCount(4)
                .seatLevelMax(3)
                // 方控走固件 GLOBAL_BUTTON 广播旁听（15 键白名单，实车投递待验证）
                .keyChannel(VehicleProfile.KeyChannel.GLOBAL_BUTTON)
                .supportedKeys(KeySignal.values())
                .readable(
                        SignalId.HVAC_POWER, SignalId.HVAC_COMPRESSOR,
                        SignalId.HVAC_CYCLE_INNER, SignalId.HVAC_DEFROST_FRONT,
                        SignalId.HVAC_DEFROST_REAR, SignalId.HVAC_TEMP_SET,
                        SignalId.HVAC_TEMP_OUTSIDE, SignalId.HVAC_FAN_LEVEL,
                        SignalId.HVAC_AIR_MODE, SignalId.HVAC_AUTO, SignalId.HVAC_SYNC,
                        SignalId.HVAC_TEMP_SET_PASSENGER, SignalId.HVAC_AIR_CLEANING,
                        SignalId.SEAT_VENT_DRIVER, SignalId.SEAT_VENT_PASSENGER,
                        SignalId.SEAT_HEAT_DRIVER, SignalId.SEAT_HEAT_PASSENGER,
                        SignalId.STEERING_HEAT,
                        SignalId.DOOR_LOCK_DRIVER, SignalId.DOOR_LOCK_ALL,
                        SignalId.TRUNK_OPEN,
                        SignalId.GEAR, SignalId.ENERGY_PERCENT, SignalId.ENERGY_RANGE_KM,
                        SignalId.TIRE_FL, SignalId.TIRE_FR, SignalId.TIRE_RL, SignalId.TIRE_RR,
                        SignalId.LIGHT_LOW_BEAM, SignalId.LIGHT_HIGH_BEAM,
                        SignalId.LIGHT_DRL, SignalId.LIGHT_TURN,
                        SignalId.LIGHT_TURN_LEFT, SignalId.LIGHT_TURN_RIGHT)
                .writable(
                        SignalId.HVAC_POWER, SignalId.HVAC_COMPRESSOR,
                        SignalId.HVAC_CYCLE_INNER, SignalId.HVAC_DEFROST_FRONT,
                        SignalId.HVAC_DEFROST_REAR, SignalId.HVAC_TEMP_SET,
                        SignalId.HVAC_FAN_LEVEL, SignalId.HVAC_AIR_MODE,
                        SignalId.SEAT_VENT_DRIVER, SignalId.SEAT_VENT_PASSENGER,
                        SignalId.SEAT_HEAT_DRIVER, SignalId.SEAT_HEAT_PASSENGER,
                        SignalId.DOOR_LOCK_ALL, SignalId.TRUNK_OPEN)
                .build();
    }

    /** 未识别的现代/起亚车型：保守能力集，范围取通用值，待实车确认后建专属档案 */
    public static VehicleProfile genericHk() {
        return new VehicleProfile.Builder("hk-generic")
                .brand(VehicleProfile.Brand.UNKNOWN)
                .displayName("现代/起亚车机（未识别车型）")
                .energyType(VehicleProfile.EnergyType.UNKNOWN)
                .hvacTempRangeC(16, 32)
                .hvacFanMax(8)
                .hvacAirModeCount(7)
                .seatLevelMax(3)
                .readable(
                        SignalId.HVAC_POWER, SignalId.HVAC_TEMP_SET,
                        SignalId.HVAC_TEMP_OUTSIDE, SignalId.HVAC_FAN_LEVEL,
                        SignalId.GEAR, SignalId.ENERGY_PERCENT, SignalId.ENERGY_RANGE_KM)
                .build();
    }
}
