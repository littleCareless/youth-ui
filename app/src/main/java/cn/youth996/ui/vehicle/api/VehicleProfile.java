/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.vehicle.api;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * 车型档案：某一款现代/起亚车型「有什么、范围多大」的声明。
 *
 * UI 按档案渲染（温度/风量范围、座椅档位数、能量类型、信号是否支持），
 * 不写死任何一款车的数值。新增车型 = 新增一份档案 + 协议映射，
 * UI 与车控层代码不动。档案只描述能力，不包含协议属性 ID。
 */
public final class VehicleProfile {

    public enum Brand { HYUNDAI, KIA, UNKNOWN }

    public enum EnergyType { FUEL, ELECTRIC, HYBRID, UNKNOWN }

    /** 方控输入通道：固件 GLOBAL_BUTTON 广播 / 无障碍遗留（比亚迪键名表）/ 未接入 */
    public enum KeyChannel { GLOBAL_BUTTON, ACCESSIBILITY_LEGACY, NONE }

    /** 档案 id，如 "kia-k5-dl3-2021-cn" */
    public final String id;
    public final Brand brand;
    /** 展示名，如 "悦达起亚 K5 凯酷 2021款" */
    public final String displayName;
    public final EnergyType energyType;

    // 空调范围（UI 步进与校验以此为准）
    public final int hvacTempMinC;
    public final int hvacTempMaxC;
    public final int hvacFanMax;
    /** 风向模式数量（模式编号 0..count-1，语义由协议层翻译） */
    public final int hvacAirModeCount;
    /** 座椅加热/通风档位数（不含关闭） */
    public final int seatLevelMax;

    /** 原厂空调应用包名；未知为 null，UI 据此隐藏/降级入口 */
    public final String factoryHvacPackage;
    /** 原厂语音助手入口标识；未知为 null */
    public final String factoryVoiceEntry;
    /** 原厂设置应用包名；未知为 null，UI 回退系统设置 */
    public final String factorySettingsPackage;
    /** 原厂 360 影像应用包名；未知为 null，转向小窗不拉起任何应用 */
    public final String factoryAvcPackage;
    /** 原厂 360 界面 Activity；未知为 null */
    public final String factoryAvcActivity;

    /** 方控通道类型，UI 据此决定按键设置页形态 */
    public final KeyChannel keyChannel;
    private final Set<KeySignal> supportedKeys;
    private final Set<SignalId> readable;
    private final Set<SignalId> writable;

    private VehicleProfile(Builder builder) {
        id = builder.id;
        brand = builder.brand;
        displayName = builder.displayName;
        energyType = builder.energyType;
        hvacTempMinC = builder.hvacTempMinC;
        hvacTempMaxC = builder.hvacTempMaxC;
        hvacFanMax = builder.hvacFanMax;
        hvacAirModeCount = builder.hvacAirModeCount;
        seatLevelMax = builder.seatLevelMax;
        factoryHvacPackage = builder.factoryHvacPackage;
        factoryVoiceEntry = builder.factoryVoiceEntry;
        factorySettingsPackage = builder.factorySettingsPackage;
        factoryAvcPackage = builder.factoryAvcPackage;
        factoryAvcActivity = builder.factoryAvcActivity;
        keyChannel = builder.keyChannel;
        supportedKeys = builder.supportedKeys.isEmpty()
                ? Collections.emptySet()
                : Collections.unmodifiableSet(EnumSet.copyOf(builder.supportedKeys));
        readable = Collections.unmodifiableSet(EnumSet.copyOf(builder.readable));
        writable = Collections.unmodifiableSet(EnumSet.copyOf(builder.writable));
    }

    public boolean supportsKey(KeySignal key) {
        return supportedKeys.contains(key);
    }

    public Set<KeySignal> supportedKeys() {
        return supportedKeys;
    }

    public boolean canRead(SignalId signal) {
        return readable.contains(signal);
    }

    public boolean canWrite(SignalId signal) {
        return writable.contains(signal);
    }

    public Set<SignalId> readableSignals() {
        return readable;
    }

    public Set<SignalId> writableSignals() {
        return writable;
    }

    public static final class Builder {
        private final String id;
        private Brand brand = Brand.UNKNOWN;
        private String displayName = "";
        private EnergyType energyType = EnergyType.UNKNOWN;
        private int hvacTempMinC = 16;
        private int hvacTempMaxC = 32;
        private int hvacFanMax = 8;
        private int hvacAirModeCount = 7;
        private int seatLevelMax = 3;
        private String factoryHvacPackage;
        private String factoryVoiceEntry;
        private String factorySettingsPackage;
        private String factoryAvcPackage;
        private String factoryAvcActivity;
        private KeyChannel keyChannel = KeyChannel.NONE;
        private final Set<KeySignal> supportedKeys = EnumSet.noneOf(KeySignal.class);
        private final Set<SignalId> readable = EnumSet.noneOf(SignalId.class);
        private final Set<SignalId> writable = EnumSet.noneOf(SignalId.class);

        public Builder(String id) {
            this.id = id;
        }

        public Builder brand(Brand value) { brand = value; return this; }
        public Builder displayName(String value) { displayName = value; return this; }
        public Builder energyType(EnergyType value) { energyType = value; return this; }
        public Builder hvacTempRangeC(int min, int max) {
            hvacTempMinC = min; hvacTempMaxC = max; return this;
        }
        public Builder hvacFanMax(int value) { hvacFanMax = value; return this; }
        public Builder hvacAirModeCount(int value) { hvacAirModeCount = value; return this; }
        public Builder seatLevelMax(int value) { seatLevelMax = value; return this; }
        public Builder factoryHvacPackage(String value) { factoryHvacPackage = value; return this; }
        public Builder factoryVoiceEntry(String value) { factoryVoiceEntry = value; return this; }
        public Builder factorySettingsPackage(String value) { factorySettingsPackage = value; return this; }
        public Builder factoryAvc(String pkg, String activity) {
            factoryAvcPackage = pkg; factoryAvcActivity = activity; return this;
        }

        public Builder keyChannel(KeyChannel value) { keyChannel = value; return this; }

        public Builder supportedKeys(KeySignal... keys) {
            Collections.addAll(supportedKeys, keys);
            return this;
        }

        public Builder readable(SignalId... signals) {
            Collections.addAll(readable, signals);
            return this;
        }

        public Builder writable(SignalId... signals) {
            Collections.addAll(writable, signals);
            return this;
        }

        public VehicleProfile build() {
            return new VehicleProfile(this);
        }
    }
}
