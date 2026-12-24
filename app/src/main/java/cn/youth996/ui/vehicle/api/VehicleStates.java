/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.vehicle.api;

/**
 * 领域状态快照（车控层组装，UI 直接消费）。
 * 所有字段 -1 表示不可用；取值语义见 {@link SignalId}。
 */
public final class VehicleStates {

    private VehicleStates() {
    }

    /** 空调快照 */
    public static final class HvacState {
        public int power = -1;
        public int compressor = -1;
        /** 设定温度（℃ 整数） */
        public int tempSet = -1;
        /** 副驾设定温度（℃ 整数） */
        public int tempSetPassenger = -1;
        public int airCleaning = -1;
        public int tempOutside = -1;
        public int fanLevel = -1;
        public int airMode = -1;
        /** 1=内循环 0=外循环 */
        public int cycleInner = -1;
        public int defrostFront = -1;
        public int defrostRear = -1;
        public int auto = -1;
        public int sync = -1;

        public HvacState copy() {
            HvacState copy = new HvacState();
            copy.power = power;
            copy.compressor = compressor;
            copy.tempSet = tempSet;
            copy.tempSetPassenger = tempSetPassenger;
            copy.airCleaning = airCleaning;
            copy.tempOutside = tempOutside;
            copy.fanLevel = fanLevel;
            copy.airMode = airMode;
            copy.cycleInner = cycleInner;
            copy.defrostFront = defrostFront;
            copy.defrostRear = defrostRear;
            copy.auto = auto;
            copy.sync = sync;
            return copy;
        }
    }

    /** 行驶/能量/胎压快照（燃油与纯电共用，类型见档案） */
    public static final class DriveState {
        /** 0=P 1=R 2=N 3=D */
        public int gear = -1;
        public int energyPercent = -1;
        public int energyRangeKm = -1;
        /** 胎压 kPa：左前、右前、左后、右后 */
        public int tireFl = -1;
        public int tireFr = -1;
        public int tireRl = -1;
        public int tireRr = -1;
        /** 1=已上锁 0=已解锁 */
        public int doorLocked = -1;
    }

    /** 车身快照（车模联动/状态栏用）：开度百分比或 0/1 */
    public static final class BodyState {
        public int windowFl = -1;
        public int windowFr = -1;
        public int windowRl = -1;
        public int windowRr = -1;
        public int doorFl = -1;
        public int doorFr = -1;
        public int doorRl = -1;
        public int doorRr = -1;
        public int trunkOpen = -1;
        public int sunroof = -1;
        public int sunshade = -1;
        public int lightLowBeam = -1;
        public int lightHighBeam = -1;
        public int lightDrl = -1;
        /** 0=无 1=左 2=右 3=双闪 */
        public int lightTurn = -1;
    }

    /** 座椅快照：档位 0=关 1..N */
    public static final class SeatState {
        public int ventDriver = -1;
        public int ventPassenger = -1;
        public int heatDriver = -1;
        public int heatPassenger = -1;
        public int steeringHeat = -1;
    }

    /** 驾驶辅助快照（信号待各车型确认） */
    public static final class AdasState {
        /** 车道保持类功能是否激活：1=激活 0=退出 -1=无法判断 */
        public int laneKeepingActive = -1;
    }
}
