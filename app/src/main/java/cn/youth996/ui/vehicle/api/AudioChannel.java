package cn.youth996.ui.vehicle.api;
import android.media.AudioAttributes;
/** 桌面自有声音的领域声道。usage 为标准 AudioAttributes 用途，组映射在协议层。 */
public enum AudioChannel {
    MEDIA(AudioAttributes.USAGE_MEDIA),
    NAVIGATION(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE),
    VOICE(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY),
    SYSTEM(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION);
    public final int usage;
    AudioChannel(int usage) { this.usage = usage; }
    public AudioAttributes attributes() {
        return new AudioAttributes.Builder().setUsage(usage)
                .setContentType(this == MEDIA ? AudioAttributes.CONTENT_TYPE_MUSIC
                        : AudioAttributes.CONTENT_TYPE_SPEECH).build();
    }
}
