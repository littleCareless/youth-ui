package cn.youth996.ui.automation;

import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import cn.youth996.ui.vehicle.api.SignalId;
import cn.youth996.ui.vehicle.api.VehicleProfile;
import cn.youth996.ui.vehicle.protocol.ProfileRegistry;

/**
 * 自动化可用的触发条件与动作目录。
 *
 * 车辆条件/动作的 key 是领域信号 id（SignalId.id），与车型协议无关；
 * 温度/风速/座椅档位选项按当前车型档案生成。信号未接入时条件恒为
 * 未知、动作返回失败，不造假。
 */
public final class AutomationCatalog {

    public static final String ACTION_DESKTOP = "desktop";
    public static final String SOURCE_BOOT = "boot";
    public static final String SOURCE_FEATURE = "feature";
    public static final String SOURCE_VEHICLE = "vehicle";
    /** ADAS 状态（信号待各车型确认） */
    public static final String SOURCE_ADAS = "adas";

    public static final String OP_EQ = "EQ";
    public static final String OP_NE = "NE";
    public static final String OP_GT = "GT";
    public static final String OP_LT = "LT";
    public static final String OP_GE = "GE";
    public static final String OP_LE = "LE";

    public static final String[] OP_LABELS = {"等于", "不等于", "大于", "小于", "大于等于", "小于等于"};
    public static final String[] OP_CODES = {OP_EQ, OP_NE, OP_GT, OP_LT, OP_GE, OP_LE};

    /** 触发条件定义 */
    public static final class Feature {
        public final String source;
        public final String key;
        public final String label;
        public final String[] optionLabels;
        public final int[] optionValues;

        Feature(String source, String key, String label, String[] optionLabels, int[] optionValues) {
            this.source = source;
            this.key = key;
            this.label = label;
            this.optionLabels = optionLabels;
            this.optionValues = optionValues;
        }

        public boolean hasOptions() {
            return optionLabels != null && optionLabels.length > 0;
        }
    }

    /** 动作定义 */
    public static final class ActionDef {
        public final String type;
        public final String key;
        public final String label;
        public final String[] optionLabels;
        public final int[] optionValues;
        public final String hint;

        ActionDef(String type, String key, String label, String[] optionLabels,
                  int[] optionValues, String hint) {
            this.type = type;
            this.key = key;
            this.label = label;
            this.optionLabels = optionLabels;
            this.optionValues = optionValues;
            this.hint = hint;
        }

        public boolean hasOptions() {
            return optionLabels != null && optionLabels.length > 0;
        }
    }

    private static final String[] ON_OFF = {"关闭", "开启"};
    private static final int[] ON_OFF_VALUES = {0, 1};
    private static String[] levelLabels(VehicleProfile profile) {
        String[] all = {"关闭", "一档", "二档", "三档", "四档"};
        int count = Math.min(all.length, profile.seatLevelMax + 1);
        String[] labels = new String[count];
        System.arraycopy(all, 0, labels, 0, count);
        return labels;
    }

    private static int[] levelValues(VehicleProfile profile) {
        int[] values = new int[profile.seatLevelMax + 1];
        for (int i = 0; i < values.length; i++) {
            values[i] = i;
        }
        return values;
    }
    /** 车门 / 安全带 / 车道线识别状态 */
    private static final String[] OPEN_CLOSED = {"关闭", "打开"};
    private static final int[] OPEN_CLOSED_VALUES = {0, 1};
    private static final String[] BELT_LABELS = {"未系", "已系"};
    private static final int[] BELT_VALUES = {0, 1};
    private static final String[] LINE_LABELS = {"未识别", "已识别"};
    private static final int[] LINE_VALUES = {0, 1};
    private static String[] tempLabels(VehicleProfile profile) {
        int count = profile.hvacTempMaxC - profile.hvacTempMinC + 1;
        String[] labels = new String[count];
        for (int i = 0; i < count; i++) {
            labels[i] = (profile.hvacTempMinC + i) + "℃";
        }
        return labels;
    }

    private static int[] tempValues(VehicleProfile profile) {
        int count = profile.hvacTempMaxC - profile.hvacTempMinC + 1;
        int[] values = new int[count];
        for (int i = 0; i < count; i++) {
            values[i] = profile.hvacTempMinC + i;
        }
        return values;
    }

    private static String[] windLabels(VehicleProfile profile) {
        String[] labels = new String[profile.hvacFanMax + 1];
        labels[0] = "关闭";
        for (int i = 1; i < labels.length; i++) {
            labels[i] = i + "档";
        }
        return labels;
    }

    private static int[] windValues(VehicleProfile profile) {
        int[] values = new int[profile.hvacFanMax + 1];
        for (int i = 0; i < values.length; i++) {
            values[i] = i;
        }
        return values;
    }

    private static final String[] WIND_MODE_LABELS_ALL =
            {"吹脸", "脸+脚", "吹脚", "脚+玻璃", "吹玻璃", "脸+脚+玻璃", "脸+玻璃"};

    private static String[] windModeLabels(VehicleProfile profile) {
        int count = Math.min(WIND_MODE_LABELS_ALL.length, profile.hvacAirModeCount);
        String[] labels = new String[count];
        System.arraycopy(WIND_MODE_LABELS_ALL, 0, labels, 0, count);
        return labels;
    }

    private static int[] windModeValues(VehicleProfile profile) {
        int count = Math.min(WIND_MODE_LABELS_ALL.length, profile.hvacAirModeCount);
        int[] values = new int[count];
        for (int i = 0; i < count; i++) {
            values[i] = i;
        }
        return values;
    }

    private static VehicleProfile profile() {
        return ProfileRegistry.detectProfile(null);
    }

    private static List<Feature> buildConditions() {
        VehicleProfile profile = profile();
        String[] levelLabels = levelLabels(profile);
        int[] levelValues = levelValues(profile);
        List<Feature> conditions = new ArrayList<>();
        conditions.add(new Feature(SOURCE_BOOT, "boot_completed", "开机启动", null, null));
        // 空调 / 灯光
        conditions.add(feature(SignalId.HVAC_POWER.id, "空调开关", ON_OFF, ON_OFF_VALUES));
        conditions.add(feature(SignalId.HVAC_DEFROST_FRONT.id, "前除霜", ON_OFF, ON_OFF_VALUES));
        conditions.add(feature(SignalId.HVAC_DEFROST_REAR.id, "后除霜", ON_OFF, ON_OFF_VALUES));
        conditions.add(feature(SignalId.HVAC_TEMP_SET.id, "空调温度", null, null));
        conditions.add(feature(SignalId.HVAC_TEMP_OUTSIDE.id, "车外温度", null, null));
        conditions.add(feature(SignalId.HVAC_COMPRESSOR.id, "A/C模式", ON_OFF, ON_OFF_VALUES));
        conditions.add(feature(SignalId.HVAC_CYCLE_INNER.id, "内循环", ON_OFF, ON_OFF_VALUES));
        conditions.add(feature(SignalId.LIGHT_TURN_LEFT.id, "左转向灯", ON_OFF, ON_OFF_VALUES));
        conditions.add(feature(SignalId.LIGHT_TURN_RIGHT.id, "右转向灯", ON_OFF, ON_OFF_VALUES));
        conditions.add(feature(SignalId.LIGHT_HIGH_BEAM.id, "远光灯", ON_OFF, ON_OFF_VALUES));
        conditions.add(feature(SignalId.LIGHT_LOW_BEAM.id, "近光灯", ON_OFF, ON_OFF_VALUES));
        // ADAS：LCC/智能领航状态（TJA/ICA 激活或车道保持转向控制中视为激活）
        conditions.add(new Feature(SOURCE_ADAS, "lcc", "LCC 状态",
                new String[]{"退出", "激活"}, new int[]{0, 1}));
        // ADAS 其它行车信号（模块 1038，可直接按特性名读取）
        // 门窗
        conditions.add(feature(SignalId.DOOR_LOCK_DRIVER.id, "主驾锁",
                new String[]{"已解锁", "已上锁"}, new int[]{0, 1}));
        conditions.add(feature(SignalId.TRUNK_OPEN.id, "后备箱",
                new String[]{"关闭", "打开"}, new int[]{0, 1}));
        // 座椅
        conditions.add(feature(SignalId.SEAT_VENT_DRIVER.id, "主驾座椅通风",
                levelLabels, levelValues));
        conditions.add(feature(SignalId.SEAT_VENT_PASSENGER.id, "副驾座椅通风",
                levelLabels, levelValues));
        conditions.add(feature(SignalId.SEAT_HEAT_DRIVER.id, "主驾座椅加热",
                levelLabels, levelValues));
        conditions.add(feature(SignalId.SEAT_HEAT_PASSENGER.id, "副驾座椅加热",
                levelLabels, levelValues));
        // 车辆状态
        conditions.add(vehicle(SignalId.GEAR.id, "档位",
                new String[]{"P档", "R档", "N档", "D档"}, new int[]{0, 1, 2, 3}));
        conditions.add(vehicle(SignalId.ENERGY_PERCENT.id, "能量百分比", null, null));
        conditions.add(vehicle(SignalId.ENERGY_RANGE_KM.id, "剩余续航", null, null));
        conditions.add(vehicle(SignalId.DOOR_LOCK_ALL.id, "门锁",
                new String[]{"已解锁", "已上锁"}, new int[]{0, 1}));
        conditions.add(vehicle(SignalId.TIRE_FL.id, "左前胎压", null, null));
        conditions.add(vehicle(SignalId.TIRE_FR.id, "右前胎压", null, null));
        conditions.add(vehicle(SignalId.TIRE_RL.id, "左后胎压", null, null));
        conditions.add(vehicle(SignalId.TIRE_RR.id, "右后胎压", null, null));
        return Collections.unmodifiableList(conditions);
    }

    private static List<ActionDef> buildActions() {
        VehicleProfile profile = profile();
        String[] levelLabels = levelLabels(profile);
        int[] levelValues = levelValues(profile);
        List<ActionDef> actions = new ArrayList<>();
        // 通用动作
        actions.add(new ActionDef("app", "", "操作APP", null, null, "选择应用"));
        actions.add(new ActionDef(ACTION_DESKTOP, "", "返回桌面", null, null, null));
        actions.add(new ActionDef("delay", "", "延迟执行", null, null, "延迟毫秒"));
        actions.add(new ActionDef("tts", "", "语音播报", null, null, "播报内容"));
        actions.add(new ActionDef("music", "", "音乐控制",
                new String[]{"播放/暂停", "下一首", "上一首"}, new int[]{0, 1, 2}, null));
        actions.add(new ActionDef("volume", "", "调整音量", null, null, "音量 0-100"));
        // 车辆动作
        actions.add(action(SignalId.HVAC_POWER.id, "开关空调", ON_OFF, ON_OFF_VALUES));
        actions.add(action(SignalId.HVAC_DEFROST_FRONT.id, "前除霜", ON_OFF, ON_OFF_VALUES));
        actions.add(action(SignalId.HVAC_DEFROST_REAR.id, "后除霜", ON_OFF, ON_OFF_VALUES));
        actions.add(action(SignalId.HVAC_COMPRESSOR.id, "A/C模式", ON_OFF, ON_OFF_VALUES));
        actions.add(action(SignalId.HVAC_CYCLE_INNER.id, "内循环", ON_OFF, ON_OFF_VALUES));
        actions.add(action(SignalId.HVAC_TEMP_SET.id, "空调温度", tempLabels(profile), tempValues(profile)));
        actions.add(action(SignalId.HVAC_FAN_LEVEL.id, "空调风速",
                windLabels(profile), windValues(profile)));
        actions.add(action(SignalId.HVAC_AIR_MODE.id, "空调风向",
                windModeLabels(profile), windModeValues(profile)));
        actions.add(action(SignalId.SEAT_VENT_DRIVER.id, "主驾座椅通风", levelLabels, levelValues));
        actions.add(action(SignalId.SEAT_VENT_PASSENGER.id, "副驾座椅通风", levelLabels, levelValues));
        actions.add(action(SignalId.SEAT_HEAT_DRIVER.id, "主驾座椅加热", levelLabels, levelValues));
        actions.add(action(SignalId.SEAT_HEAT_PASSENGER.id, "副驾座椅加热", levelLabels, levelValues));
        actions.add(new ActionDef("trunk", "", "后备箱",
                new String[]{"关闭", "打开"}, new int[]{0, 1}, null));
        actions.add(new ActionDef("lock", "", "主驾锁",
                new String[]{"解锁", "上锁"}, new int[]{0, 1}, null));
        return Collections.unmodifiableList(actions);
    }

    private AutomationCatalog() {
    }

    private static Feature feature(String key, String label, String[] labels, int[] values) {
        return new Feature(SOURCE_FEATURE, key, label, labels, values);
    }

    private static Feature vehicle(String key, String label, String[] labels, int[] values) {
        return new Feature(SOURCE_VEHICLE, key, label, labels, values);
    }

    private static ActionDef action(String key, String label, String[] labels, int[] values) {
        return new ActionDef("feature", key, label, labels, values, null);
    }

    public static List<Feature> conditions() {
        return buildConditions();
    }

    public static List<ActionDef> actions() {
        return buildActions();
    }

    public static Feature feature(String source, String key) {
        for (Feature feature : buildConditions()) {
            if (feature.source.equals(source) && feature.key.equals(key)) {
                return feature;
            }
        }
        return null;
    }

    public static Feature featureByKey(String key) {
        for (Feature feature : buildConditions()) {
            if (feature.key.equals(key)) {
                return feature;
            }
        }
        return null;
    }

    public static ActionDef actionDef(String type, String key) {
        for (ActionDef def : buildActions()) {
            if (def.type.equals(type) && def.key.equals(key)) {
                return def;
            }
        }
        return null;
    }

    public static String opLabel(String code) {
        for (int i = 0; i < OP_CODES.length; i++) {
            if (OP_CODES[i].equals(code)) {
                return OP_LABELS[i];
            }
        }
        return OP_LABELS[0];
    }

    public static String optionLabel(Feature feature, int value) {
        if (feature != null && feature.hasOptions()) {
            for (int i = 0; i < feature.optionValues.length; i++) {
                if (feature.optionValues[i] == value) {
                    return feature.optionLabels[i];
                }
            }
        }
        return String.valueOf(value);
    }

    public static String optionLabel(ActionDef def, int value) {
        if (def != null && def.hasOptions()) {
            for (int i = 0; i < def.optionValues.length; i++) {
                if (def.optionValues[i] == value) {
                    return def.optionLabels[i];
                }
            }
        }
        return String.valueOf(value);
    }

    public static String describeCondition(AutomationTask.Condition condition) {
        if (SOURCE_BOOT.equals(condition.source)) return "车机开机完成";
        Feature feature = feature(condition.source, condition.key);
        String label = feature != null ? feature.label : condition.key;
        String valueText = feature != null ? optionLabel(feature, condition.value)
                : String.valueOf(condition.value);
        return label + " " + opLabel(condition.op) + " " + valueText;
    }

    public static String resolveAppLabel(PackageManager pm, String packageName) {
        if (packageName == null || packageName.isEmpty()) return "选择应用";
        try {
            CharSequence label = pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0));
            if (label != null && label.length() > 0) return label.toString();
        } catch (PackageManager.NameNotFoundException | SecurityException ignored) {
            // 应用已卸载或不可见时，保留包名便于识别原任务。
        }
        return packageName;
    }

    private static String describeAction(PackageManager pm, AutomationTask.Action action) {
        switch (action.type) {
            case ACTION_DESKTOP:
                return "返回桌面";
            case "delay":
                return "延迟 " + action.delayMs + "ms";
            case "tts":
                return "播报「" + action.text + "」";
            case "app":
                return action.packageName.isEmpty() ? "打开应用" : "打开 " + resolveAppLabel(pm, action.packageName);
            case "volume":
                return "音量 " + action.value;
            case "trunk":
            case "lock":
            case "music": {
                ActionDef def = actionDef(action.type, action.key);
                String label = def != null ? def.label : action.type;
                String value = def != null ? optionLabel(def, action.value) : String.valueOf(action.value);
                return label + " " + value;
            }
            case "feature":
            default: {
                ActionDef def = actionDef(action.type, action.key);
                String label = def != null ? def.label : action.key;
                String value = def != null ? optionLabel(def, action.value) : String.valueOf(action.value);
                return label + " " + value;
            }
        }
    }

    /** 生成任务列表里的一行摘要 */
    public static String describeTask(PackageManager pm, AutomationTask task) {
        if (task.conditions.isEmpty()) {
            return "未设置触发条件";
        }
        StringBuilder builder = new StringBuilder("当 ");
        for (int i = 0; i < task.conditions.size(); i++) {
            if (i > 0) {
                builder.append(AutomationTask.LOGIC_OR.equals(task.logic) ? " 或 " : " 且 ");
            }
            builder.append(describeCondition(task.conditions.get(i)));
        }
        builder.append(" 时");
        if (!task.actions.isEmpty()) {
            builder.append("，执行 ");
            for (int i = 0; i < task.actions.size(); i++) {
                if (i > 0) {
                    builder.append("、");
                }
                builder.append(describeAction(pm, task.actions.get(i)));
            }
        }
        return builder.toString();
    }
}
