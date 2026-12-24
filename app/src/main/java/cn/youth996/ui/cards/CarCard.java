/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.cards;

import cn.youth996.ui.vehicle.api.SignalId;

/**
 * 桌面控车卡片（UI 层）：图标 + 名称 + 绑定的领域信号。
 * 不包含任何车型协议信息；信号是否支持由车型档案决定，
 * 执行语义（取反/档位循环）由车控层 VehicleController 承担。
 */
public final class CarCard {

    public enum Kind {
        /** 开关量取反 */
        TOGGLE,
        /** 档位循环（座椅加热/通风） */
        LEVEL,
        /** 中控门锁 */
        DOOR_LOCK,
        /** 后备箱 */
        TRUNK
    }

    public final String id;
    public final String label;
    /** assets/webui/img/widget/ 下的图标文件名（未激活时显示） */
    public final String icon;
    /** 激活状态下显示的图标 */
    public String iconOn;
    public final Kind kind;
    /** 绑定的领域信号 */
    public final SignalId signal;

    public CarCard(String id, String label, String icon, Kind kind, SignalId signal) {
        this.id = id;
        this.label = label;
        this.icon = icon;
        this.iconOn = icon;
        this.kind = kind;
        this.signal = signal;
    }

    public CarCard onIcon(String iconOn) {
        this.iconOn = iconOn;
        return this;
    }
}
