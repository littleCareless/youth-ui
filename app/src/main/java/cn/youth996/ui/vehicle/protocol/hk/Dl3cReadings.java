package cn.youth996.ui.vehicle.protocol.hk;

import java.util.Locale;

/** T3113C 230717 静态映射。仅用于诊断，不参与控车和自动化。 */
final class Dl3cReadings {
    static final int IGNITION = 0x11400409, ENGINE = 0x21401002, GEAR = 0x11400400,
            BRAKE = 0x11200402, UNIT = 0x21406005, SPEED = 0x21406003,
            RANGE = 0x21406017, STANDARD_SPEED = 0x11600207, LOW = 0x11200405,
            DOOR = 0x26403001, WINDOW = 0x23403018;

    static String format(int id, Object value, Object unit) {
        if (value instanceof Boolean && (id == BRAKE || id == LOW)) {
            return (Boolean) value ? "是" : "否";
        }
        if (id == STANDARD_SPEED && value instanceof Float) {
            float speed = (Float) value;
            return speed >= 0 && speed < 511
                    ? String.format(Locale.ROOT, "%.1f km/h", speed * 3.6) : "无效";
        }
        if (!(value instanceof Integer)) return "未解码";
        int n = (Integer) value;
        switch (id) {
            case ENGINE:
                switch (n) {
                    case 0: return "停止";
                    case 1: return "起动中";
                    case 2: return "失速";
                    case 3: return "运转";
                    case 7: return "故障";
                    case 8: return "无效";
                    default: return "未知";
                }
            case IGNITION: return n == 3 ? "ACC" : n == 4 ? "ON" : "未知";
            case GEAR:
                switch (n) {
                    case 1: return "N";
                    case 2: return "R";
                    case 4: return "P";
                    case 8: return "D";
                    default: return "未知";
                }
            case UNIT: return n == 0 ? "km/h" : n == 1 ? "mph" : "未知";
            case SPEED:
                if (n < 0 || n >= 511) return "无效";
                if (Integer.valueOf(0).equals(unit)) return n + " km/h";
                if (Integer.valueOf(1).equals(unit)) return n + " mph";
                return "单位待确认";
            case RANGE: return "距离单位待确认";
            default: return "未解码";
        }
    }
}
