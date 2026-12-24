package cn.youth996.ui.cards;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import cn.youth996.ui.vehicle.api.SignalId;

/**
 * 桌面控车卡片清单与设置存储
 *
 * 卡片绑定领域信号，车型是否支持由档案决定；不支持的卡片在设置中仍可管理、执行时明确失败。
 * 设置沿用现有 cards_settings，通过广播通知桌面实时刷新。
 */
public final class CarCardStore {

    public static final String PREFS_NAME = "cards_settings";
    public static final String KEY_SHOW_CARDS = "show_cards";
    public static final String KEY_CARD_CORNER_RADIUS = "card_corner_radius";
    public static final String KEY_CARD_ALPHA = "card_alpha";
    public static final String KEY_CARD_SHADOW = "card_shadow";
    public static final String KEY_CARD_COLUMNS = "card_columns";
    public static final String KEY_ENABLED_CARDS = "enabled_cards";
    public static final String KEY_QUICK_CONTROLS = "quick_controls";

    /** 快捷控制按钮数量限制：默认 2 个，最少 2 个，最多 4 个 */
    public static final int QUICK_MIN = 2;
    public static final int QUICK_MAX = 4;

    private static final String[] DEFAULT_QUICK_CONTROLS = {"door_lock", "trunk"};

    public static final String ACTION_CARDS_CHANGED = "cn.youth996.ui.ACTION_CARDS_CHANGED";

    /** 默认启用：与参考桌面初始布局一致，6 张正好两行 */
    private static final String[] DEFAULT_ENABLED = {
            "ac_power", "ac_compressor", "ac_cycle",
            "ac_defrost_front", "seat_heat_driver", "seat_vent_driver"
    };

    private static List<CarCard> cards;

    private CarCardStore() {
    }

    public static synchronized List<CarCard> all() {
        if (cards == null) {
            cards = buildCards();
        }
        return cards;
    }

    public static CarCard byId(String id) {
        for (CarCard card : all()) {
            if (card.id.equals(id)) {
                return card;
            }
        }
        return null;
    }

    /** 当前已启用的卡片，按清单顺序返回 */
    public static List<CarCard> enabled(Context context) {
        List<String> ids = enabledIds(context);
        List<CarCard> result = new ArrayList<>();
        for (CarCard card : all()) {
            if (ids.contains(card.id)) {
                result.add(card);
            }
        }
        return result;
    }

    public static List<String> enabledIds(Context context) {
        String raw = prefs(context).getString(KEY_ENABLED_CARDS, null);
        if (raw == null) {
            return new ArrayList<>(Arrays.asList(DEFAULT_ENABLED));
        }
        List<String> ids = new ArrayList<>();
        for (String id : raw.split(",")) {
            if (!id.isEmpty() && !ids.contains(id) && byId(id) != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    public static boolean isEnabled(Context context, String id) {
        return enabledIds(context).contains(id);
    }

    public static void setEnabled(Context context, String id, boolean enabled) {
        List<String> ids = enabledIds(context);
        if (enabled) {
            if (!ids.contains(id)) {
                ids.add(id);
            }
        } else {
            ids.remove(id);
        }
        prefs(context).edit().putString(KEY_ENABLED_CARDS, join(ids)).apply();
    }

    public static boolean isShowCards(Context context) {
        return prefs(context).getBoolean(KEY_SHOW_CARDS, true);
    }

    /** 车辆卡片上的快捷控制按钮（按选择顺序） */
    public static List<CarCard> quickControls(Context context) {
        List<CarCard> result = new ArrayList<>();
        for (String id : quickControlIds(context)) {
            CarCard card = byId(id);
            if (card != null) {
                result.add(card);
            }
        }
        return result;
    }

    public static List<String> quickControlIds(Context context) {
        String raw = prefs(context).getString(KEY_QUICK_CONTROLS, null);
        if (raw == null) {
            return new ArrayList<>(Arrays.asList(DEFAULT_QUICK_CONTROLS));
        }
        List<String> ids = new ArrayList<>();
        for (String id : raw.split(",")) {
            if (!id.isEmpty() && !ids.contains(id) && byId(id) != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    public static boolean isQuickControl(Context context, String id) {
        return quickControlIds(context).contains(id);
    }

    /** 添加快捷控制，最多 4 个；超过上限返回 false */
    public static boolean addQuickControl(Context context, String id) {
        List<String> ids = quickControlIds(context);
        if (ids.contains(id)) {
            return true;
        }
        if (ids.size() >= QUICK_MAX) {
            return false;
        }
        ids.add(id);
        prefs(context).edit().putString(KEY_QUICK_CONTROLS, join(ids)).apply();
        return true;
    }

    /** 移除快捷控制，最少保留 2 个；低于下限返回 false */
    public static boolean removeQuickControl(Context context, String id) {
        List<String> ids = quickControlIds(context);
        if (!ids.contains(id)) {
            return true;
        }
        if (ids.size() <= QUICK_MIN) {
            return false;
        }
        ids.remove(id);
        prefs(context).edit().putString(KEY_QUICK_CONTROLS, join(ids)).apply();
        return true;
    }

    public static int getCornerRadius(Context context) {
        return prefs(context).getInt(KEY_CARD_CORNER_RADIUS, 15);
    }

    public static int getAlphaPercent(Context context) {
        return prefs(context).getInt(KEY_CARD_ALPHA, 80);
    }

    public static boolean isShadowEnabled(Context context) {
        return prefs(context).getBoolean(KEY_CARD_SHADOW, true);
    }

    /** 桌面卡片列数，取值 3-5 */
    public static int getColumns(Context context) {
        int columns = prefs(context).getInt(KEY_CARD_COLUMNS, 3);
        return Math.max(3, Math.min(5, columns));
    }

    /** 通知桌面与设置页刷新卡片 */
    public static void notifyChanged(Context context) {
        Intent intent = new Intent(ACTION_CARDS_CHANGED);
        intent.setPackage(context.getPackageName());
        context.sendBroadcast(intent);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static String join(List<String> ids) {
        StringBuilder builder = new StringBuilder();
        for (String id : ids) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(id);
        }
        return builder.toString();
    }

    private static List<CarCard> buildCards() {
        List<CarCard> list = new ArrayList<>();
        list.add(new CarCard("door_lock", "主驾锁", "car_lock2.png",
                CarCard.Kind.DOOR_LOCK, SignalId.DOOR_LOCK_ALL)
                .onIcon("car_lock1.png"));
        list.add(new CarCard("trunk", "后备箱", "control_trunck1.png",
                CarCard.Kind.TRUNK, SignalId.TRUNK_OPEN)
                .onIcon("control_trunck0.png"));
        list.add(new CarCard("ac_power", "空调开关", "control_ac_power0.png",
                CarCard.Kind.TOGGLE, SignalId.HVAC_POWER)
                .onIcon("control_ac_power1.png"));
        list.add(new CarCard("ac_compressor", "空调A/C", "control_ac_ac0.png",
                CarCard.Kind.TOGGLE, SignalId.HVAC_COMPRESSOR)
                .onIcon("control_ac_ac1.png"));
        list.add(new CarCard("ac_cycle", "内循环", "control_ac_cycle0.png",
                CarCard.Kind.TOGGLE, SignalId.HVAC_CYCLE_INNER)
                .onIcon("control_ac_cycle1.png"));
        list.add(new CarCard("ac_defrost_front", "前除霜", "control_ac_qcs0.png",
                CarCard.Kind.TOGGLE, SignalId.HVAC_DEFROST_FRONT)
                .onIcon("control_ac_qcs1.png"));
        list.add(new CarCard("ac_defrost_rear", "后除霜", "control_ac_hcs0.png",
                CarCard.Kind.TOGGLE, SignalId.HVAC_DEFROST_REAR)
                .onIcon("control_ac_hcs1.png"));
        list.add(new CarCard("seat_vent_driver", "主驾通风", "control_seat_vent1.png",
                CarCard.Kind.LEVEL, SignalId.SEAT_VENT_DRIVER));
        list.add(new CarCard("seat_heat_driver", "主驾加热", "control_seat_vent2.png",
                CarCard.Kind.LEVEL, SignalId.SEAT_HEAT_DRIVER));
        list.add(new CarCard("seat_vent_passenger", "副驾通风", "control_seat_vent3.png",
                CarCard.Kind.LEVEL, SignalId.SEAT_VENT_PASSENGER));
        list.add(new CarCard("seat_heat_passenger", "副驾加热", "control_seat_vent3.png",
                CarCard.Kind.LEVEL, SignalId.SEAT_HEAT_PASSENGER));
        return list;
    }
}
