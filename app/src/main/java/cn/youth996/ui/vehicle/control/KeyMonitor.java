/*
 * Copyright (C) 2026 littleCareless
 *
 * Modified from youth-ui (Copyright the youth-ui authors), licensed under
 * the Apache License, Version 2.0. See the LICENSE file in the project root.
 */
package cn.youth996.ui.vehicle.control;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import cn.youth996.ui.vehicle.api.KeySignal;

/**
 * 车控层按键旁听状态：逐键计数、最近事件日志、动作映射占位。
 *
 * 协议层（各车型输入通道）把原始事件翻译成领域 {@link KeySignal}
 * 后喂到这里；UI 只读本类快照展示。当前阶段只计数不执行动作，
 * 动作映射等实车投递验证后在车控层开放（截断类另行拍板）。
 *
 * 计数持久化到 SharedPreferences，重启后仍可对照实车验证；
 * 最近事件日志仅内存保留最近 50 条。
 */
public final class KeyMonitor {

    private static final String TAG = "KeyMonitor";
    private static final String PREFS = "key_monitor";
    private static final int LOG_CAP = 50;

    public enum Phase { DOWN, UP, LONG_PRESS }

    /** 单键统计快照 */
    public static final class KeyStats {
        public int downCount;
        public int upCount;
        public int longCount;
        public long lastTimeMs;
    }

    private static final Map<KeySignal, KeyStats> STATS = new EnumMap<>(KeySignal.class);
    private static final Deque<String> LOG = new ArrayDeque<>();
    private static int unknownCount;
    private static boolean loaded;

    private KeyMonitor() {
    }

    /** 协议层入口：记录一次领域按键事件（长按已由协议层去重）。 */
    public static synchronized void onKeyEvent(Context context, KeySignal key, Phase phase,
                                               long eventTimeMs) {
        ensureLoaded(context);
        KeyStats stats = STATS.get(key);
        if (stats == null) {
            stats = new KeyStats();
            STATS.put(key, stats);
        }
        switch (phase) {
            case DOWN: stats.downCount++; break;
            case UP: stats.upCount++; break;
            case LONG_PRESS: stats.longCount++; break;
        }
        stats.lastTimeMs = System.currentTimeMillis();
        String line = formatTime(stats.lastTimeMs) + " " + key.label + " " + phase
                + " (" + key.id + ")";
        LOG.addFirst(line);
        while (LOG.size() > LOG_CAP) {
            LOG.removeLast();
        }
        Log.i(TAG, line + " eventTime=" + eventTimeMs);
        persist(context, key, stats);
    }

    /** 白名单外键码也计数留痕，帮助实车补全物理键表。 */
    public static synchronized void onUnknownKey(Context context, int keyCode, Phase phase) {
        ensureLoaded(context);
        unknownCount++;
        String line = formatTime(System.currentTimeMillis())
                + " 未知键码 " + keyCode + " " + phase;
        LOG.addFirst(line);
        while (LOG.size() > LOG_CAP) {
            LOG.removeLast();
        }
        Log.i(TAG, line);
        prefs(context).edit().putInt("unknown.count", unknownCount).apply();
    }

    public static synchronized KeyStats stats(KeySignal key) {
        KeyStats stats = STATS.get(key);
        KeyStats copy = new KeyStats();
        if (stats != null) {
            copy.downCount = stats.downCount;
            copy.upCount = stats.upCount;
            copy.longCount = stats.longCount;
            copy.lastTimeMs = stats.lastTimeMs;
        }
        return copy;
    }

    public static synchronized int unknownCount() {
        return unknownCount;
    }

    public static synchronized List<String> recentLog() {
        return new ArrayList<>(LOG);
    }

    /** UI 入口：先加载持久化计数再读快照。 */
    public static synchronized void ensureLoaded(Context context) {
        if (loaded || context == null) {
            return;
        }
        loaded = true;
        SharedPreferences prefs = prefs(context);
        for (KeySignal key : KeySignal.values()) {
            KeyStats stats = new KeyStats();
            stats.downCount = prefs.getInt(key.id + ".down", 0);
            stats.upCount = prefs.getInt(key.id + ".up", 0);
            stats.longCount = prefs.getInt(key.id + ".long", 0);
            stats.lastTimeMs = prefs.getLong(key.id + ".last", 0);
            STATS.put(key, stats);
        }
        unknownCount = prefs.getInt("unknown.count", 0);
    }

    public static synchronized void clear(Context context) {
        STATS.clear();
        LOG.clear();
        unknownCount = 0;
        prefs(context).edit().clear().apply();
        loaded = true;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void persist(Context context, KeySignal key, KeyStats stats) {
        prefs(context).edit()
                .putInt(key.id + ".down", stats.downCount)
                .putInt(key.id + ".up", stats.upCount)
                .putInt(key.id + ".long", stats.longCount)
                .putLong(key.id + ".last", stats.lastTimeMs)
                .apply();
    }

    public static String formatTime(long ms) {
        if (ms <= 0) {
            return "—";
        }
        return new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date(ms));
    }
}
