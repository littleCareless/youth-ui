/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.vehicle.api;

/**
 * 领域按键信号：方向盘/面板按键的车型无关语义。
 *
 * 协议层把各车型原始键码翻译成这里的枚举，车控层按枚举计数/映射动作，
 * UI 只认枚举与中文名。id 为稳定持久化标识，换车型不失效。
 *
 * neverIntercept=true 的键（音量/电源/电话/HOME/MODE 等）只可旁听，
 * 任何阶段都不得截断或改义（安全边界，见线二判定报告）。
 */
public enum KeySignal {
    MEDIA_NEXT_STEP("key.media_next", "下一曲", false),
    MEDIA_PREV_STEP("key.media_prev", "上一曲", false),
    CHANNEL_UP("key.channel_up", "频道+", false),
    CHANNEL_DOWN("key.channel_down", "频道-", false),
    VOICE_ASSIST("key.voice", "语音", false),
    INFO("key.info", "信息", false),
    VOLUME_MUTE("key.volume_mute", "静音", true),
    MIC_MUTE("key.mic_mute", "麦克风静音", true),
    VOLUME_UP("key.volume_up", "音量+", true),
    VOLUME_DOWN("key.volume_down", "音量-", true),
    CALL_ANSWER("key.call_answer", "接听", true),
    CALL_END("key.call_end", "挂断", true),
    MODE("key.mode", "MODE", true),
    HOME("key.home", "HOME", true),
    POWER("key.power", "电源", true);

    public final String id;
    public final String label;
    /** 永不截断：只旁听做状态感知/计数 */
    public final boolean neverIntercept;

    KeySignal(String id, String label, boolean neverIntercept) {
        this.id = id;
        this.label = label;
        this.neverIntercept = neverIntercept;
    }
}
