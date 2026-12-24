package cn.youth996.ui.vehicle.control;
import android.content.Context;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.util.Log;
import cn.youth996.ui.vehicle.api.AudioChannel;
import cn.youth996.ui.vehicle.protocol.hk.HkAudioRouting;
import java.lang.reflect.Method;
/**
 * 车控层音频入口。媒体音量按 Car 音量组0写入（反射基础 CarAudioManager，
 * 权限 CAR_CONTROL_AUDIO_VOLUME normal）；扩展接口缺失时不把 STREAM_MUSIC
 * 冒充组0（hm fd3e654）。旋钮/HmxSystemUI 仍是音量主控，桌面只在自动化
 * 显式动作时写组音量，flags=0 不弹窗。未实车验证。
 */
public final class VehicleAudio {
    private static final String TAG = "VehicleAudio";
    private VehicleAudio() {}
    private static AudioFocusRequest voiceFocus;
    public static synchronized void requestVoiceFocus(Context ctx) {
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            voiceFocus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(AudioChannel.VOICE.attributes()).build();
            am.requestAudioFocus(voiceFocus);
        }
    }
    public static synchronized void abandonVoiceFocus(Context ctx) {
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am != null && voiceFocus != null && Build.VERSION.SDK_INT >= 26) {
            am.abandonAudioFocusRequest(voiceFocus); voiceFocus = null;
        }
    }
    /** @return true 已按组写入；false 接口不可用（不回退 STREAM_MUSIC） */
    public static boolean setMediaVolumePercent(Context ctx, int percent) {
        try {
            Class<?> carCls = Class.forName("android.car.Car");
            Object car = carCls.getMethod("createCar", Context.class).invoke(null, ctx);
            if (car == null) return false;
            Object mgr = carCls.getMethod("getCarManager", String.class).invoke(car, "audio");
            if (mgr == null) return false;
            int group = HkAudioRouting.GROUP_MEDIA;
            int max = (Integer) mgr.getClass().getMethod("getGroupMaxVolume", int.class).invoke(mgr, group);
            if (max <= 0) return false;
            int target = Math.round(max * Math.max(0, Math.min(100, percent)) / 100f);
            Method set = mgr.getClass().getMethod("setGroupVolume", int.class, int.class, int.class);
            set.invoke(mgr, group, target, 0);
            Log.i(TAG, "group0 volume " + target + "/" + max);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Car 音量组接口不可用，未写 STREAM_MUSIC", e);
            return false;
        }
    }
}
