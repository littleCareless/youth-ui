/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.vehicle.api;

/**
 * 领域信号标识（车控层对外唯一词汇）。
 *
 * UI、自动化、卡片只认这里的信号与归一化取值，不认任何车型协议细节：
 * - 开关量：0=关，1=开
 * - 档位量：0=关，1..N=档位（上限见 VehicleProfile）
 * - 百分比：0..100
 * - 温度：摄氏度整数；胎压：kPa；续航：km
 * - 不可用：-1（读不到就隐藏/提示，绝不造假）
 *
 * {@link #id} 是持久化用的稳定领域 id（自动化任务存的就是它），
 * 与协议层属性名/属性 ID 无关，换车型、换通道都不变。
 */
public enum SignalId {
    // 空调
    HVAC_POWER("hvac.power"),
    HVAC_COMPRESSOR("hvac.compressor"),
    HVAC_CYCLE_INNER("hvac.cycle_inner"),
    HVAC_DEFROST_FRONT("hvac.defrost_front"),
    HVAC_DEFROST_REAR("hvac.defrost_rear"),
    HVAC_TEMP_SET("hvac.temp_set"),
    HVAC_TEMP_SET_PASSENGER("hvac.temp_set.passenger"),
    HVAC_AIR_CLEANING("hvac.air_cleaning"),
    HVAC_TEMP_OUTSIDE("hvac.temp_outside"),
    HVAC_FAN_LEVEL("hvac.fan_level"),
    HVAC_AIR_MODE("hvac.air_mode"),
    HVAC_AUTO("hvac.auto"),
    HVAC_SYNC("hvac.sync"),
    // 座椅 / 方向盘
    SEAT_VENT_DRIVER("seat.vent.driver"),
    SEAT_VENT_PASSENGER("seat.vent.passenger"),
    SEAT_HEAT_DRIVER("seat.heat.driver"),
    SEAT_HEAT_PASSENGER("seat.heat.passenger"),
    STEERING_HEAT("steering.heat"),
    // 车身
    DOOR_LOCK_DRIVER("body.door_lock.driver"),
    DOOR_LOCK_ALL("body.door_lock.all"),
    TRUNK_OPEN("body.trunk_open"),
    WINDOW_FL("body.window.fl"),
    WINDOW_FR("body.window.fr"),
    WINDOW_RL("body.window.rl"),
    WINDOW_RR("body.window.rr"),
    DOOR_FL("body.door.fl"),
    DOOR_FR("body.door.fr"),
    DOOR_RL("body.door.rl"),
    DOOR_RR("body.door.rr"),
    SUNROOF("body.sunroof"),
    SUNSHADE("body.sunshade"),
    // 灯光（转向：0=无 1=左 2=右 3=双闪）
    LIGHT_LOW_BEAM("light.low_beam"),
    LIGHT_HIGH_BEAM("light.high_beam"),
    LIGHT_DRL("light.drl"),
    LIGHT_TURN("light.turn"),
    LIGHT_TURN_LEFT("light.turn_left"),
    LIGHT_TURN_RIGHT("light.turn_right"),
    LIGHT_FOG_FRONT("light.fog_front"),
    LIGHT_FOG_REAR("light.fog_rear"),
    // 行驶 / 能量（燃油/纯电/混动统一语义，类型见 VehicleProfile.EnergyType）
    GEAR("drive.gear"),
    ENERGY_PERCENT("drive.energy_percent"),
    ENERGY_RANGE_KM("drive.energy_range_km"),
    TIRE_FL("tire.fl"),
    TIRE_FR("tire.fr"),
    TIRE_RL("tire.rl"),
    TIRE_RR("tire.rr"),
    // 环境
    PM25_IN("env.pm25_in"),
    PM25_OUT("env.pm25_out");

    public final String id;

    SignalId(String id) {
        this.id = id;
    }

    /** 按持久化 id 查找；未知 id 返回 null（旧任务/已下线信号按未知处理）。 */
    public static SignalId fromId(String id) {
        if (id == null) {
            return null;
        }
        for (SignalId signal : values()) {
            if (signal.id.equals(id)) {
                return signal;
            }
        }
        return null;
    }
}
