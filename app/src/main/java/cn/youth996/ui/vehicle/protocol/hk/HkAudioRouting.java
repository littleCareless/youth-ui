package cn.youth996.ui.vehicle.protocol.hk;
import cn.youth996.ui.vehicle.api.AudioChannel;
/**
 * T3113C 声道/音量组映射（hm-protocol-docs fd3e654，DL3N 230717，未实车验证）。
 * 14 配置组：0媒体/通知 1导航 2通话 3闹钟 4蓝牙 5系统音 6语音 7-8无总线
 * 9铃声 10紧急 11-13无总线。模式0(LAS_UNKNOWN)旋钮不调；无 LAS 标签的
 * 焦点请求落模式0。桌面不借用百度/CarLife 标签，故自有 TTS 旋钮不可调，
 * 只保证 usage 正确进语音组6。旧 VG 常量与实际 XML 不一致，勿用。
 */
public final class HkAudioRouting {
    private HkAudioRouting() {}
    public static final int GROUP_MEDIA = 0, GROUP_NAVI = 1, GROUP_VOICE = 6, GROUP_SYSTEM = 5;
    public static final int GROUP_COUNT = 14;
    /** mode(0..19) -> group，见 mode-routing.csv */
    private static final int[] MODE_GROUP = {0,0,0,0,0,4,9,2,0,1,6,0,5,6,1,10,10,5,5,5};
    public static int groupForMode(int mode) {
        return mode >= 0 && mode < MODE_GROUP.length ? MODE_GROUP[mode] : -1;
    }
    public static int groupForChannel(AudioChannel c) {
        switch (c) {
            case NAVIGATION: return GROUP_NAVI;
            case VOICE: return GROUP_VOICE;
            case SYSTEM: return GROUP_SYSTEM;
            default: return GROUP_MEDIA;
        }
    }
}
