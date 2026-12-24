/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.vehicle.protocol.hk;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.view.KeyEvent;

import cn.youth996.ui.vehicle.api.KeySignal;
import cn.youth996.ui.vehicle.control.KeyMonitor;

/**
 * 协议层输入通道：凯酷 T3113C 固件 GLOBAL_BUTTON 定向广播旁听。
 *
 * CarMainService 按 res/xml/global_keys.xml 声明建表，逐个定向投递
 * 完整 KeyEvent（extra: android.intent.extra.KEY_EVENT）。
 * 本接收器只做键码→领域 {@link KeySignal} 翻译与长按去重，
 * 计数/状态在车控层 {@link KeyMonitor}；不截断、不改义，
 * 原厂接收器行为不受影响。第三方投递实车待验证。
 *
 * 长按由固件 800ms 合成（FLAG_LONG_PRESS，100ms 重复）：
 * 同一次按压（downTime 相同）只记一次长按；repeatCount>0 的
 * 重复 DOWN 不重复计数。
 */
public class HkGlobalButtonReceiver extends BroadcastReceiver {

    private static final String TAG = "HkGlobalButton";

    // 厂商自定义键码（不在 Android 标准 KeyEvent 常量内）
    private static final int KEYCODE_MEDIA_STEP_FORWARD = 274;
    private static final int KEYCODE_MEDIA_STEP_BACKWARD = 275;

    /** 已记长按的按压标识（downTime+keyCode），100ms 重复事件去重 */
    private static long lastLongPressMark = Long.MIN_VALUE;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            return;
        }
        KeyEvent event = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
        if (event == null) {
            Log.w(TAG, "GLOBAL_BUTTON without KeyEvent extra, action=" + intent.getAction());
            return;
        }
        int keyCode = event.getKeyCode();
        KeySignal key = mapKeyCode(keyCode);
        boolean longPress = (event.getFlags() & KeyEvent.FLAG_LONG_PRESS) != 0;
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (longPress) {
                long mark = event.getDownTime() * 1000L + keyCode;
                if (mark == lastLongPressMark) {
                    return; // 100ms 合成重复，丢弃
                }
                lastLongPressMark = mark;
                report(context, key, keyCode, KeyMonitor.Phase.LONG_PRESS, event);
            } else if (event.getRepeatCount() == 0) {
                report(context, key, keyCode, KeyMonitor.Phase.DOWN, event);
            }
        } else if (event.getAction() == KeyEvent.ACTION_UP) {
            report(context, key, keyCode, KeyMonitor.Phase.UP, event);
        }
    }

    private void report(Context context, KeySignal key, int keyCode,
                        KeyMonitor.Phase phase, KeyEvent event) {
        if (key != null) {
            KeyMonitor.onKeyEvent(context, key, phase, event.getEventTime());
        } else {
            KeyMonitor.onUnknownKey(context, keyCode, phase);
        }
    }

    /** 凯酷 15 键白名单键码 → 领域按键；白名单外返回 null。 */
    static KeySignal mapKeyCode(int keyCode) {
        switch (keyCode) {
            case KEYCODE_MEDIA_STEP_FORWARD: return KeySignal.MEDIA_NEXT_STEP;
            case KEYCODE_MEDIA_STEP_BACKWARD: return KeySignal.MEDIA_PREV_STEP;
            case KeyEvent.KEYCODE_CHANNEL_UP: return KeySignal.CHANNEL_UP;
            case KeyEvent.KEYCODE_CHANNEL_DOWN: return KeySignal.CHANNEL_DOWN;
            case KeyEvent.KEYCODE_VOICE_ASSIST: return KeySignal.VOICE_ASSIST;
            case KeyEvent.KEYCODE_INFO: return KeySignal.INFO;
            case KeyEvent.KEYCODE_VOLUME_MUTE: return KeySignal.VOLUME_MUTE;
            case KeyEvent.KEYCODE_MUTE: return KeySignal.MIC_MUTE;
            case KeyEvent.KEYCODE_VOLUME_UP: return KeySignal.VOLUME_UP;
            case KeyEvent.KEYCODE_VOLUME_DOWN: return KeySignal.VOLUME_DOWN;
            case KeyEvent.KEYCODE_CALL: return KeySignal.CALL_ANSWER;
            case KeyEvent.KEYCODE_ENDCALL: return KeySignal.CALL_END;
            case KeyEvent.KEYCODE_BUTTON_MODE: return KeySignal.MODE;
            case KeyEvent.KEYCODE_HOME: return KeySignal.HOME;
            case KeyEvent.KEYCODE_POWER: return KeySignal.POWER;
            default: return null;
        }
    }
}
