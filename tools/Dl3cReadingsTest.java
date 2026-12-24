package cn.youth996.ui.vehicle.protocol.hk;

import static cn.youth996.ui.vehicle.protocol.hk.Dl3cReadings.*;

public class Dl3cReadingsTest {
    static int count;
    static void check(int id, Object raw, Object unit, String expected) {
        String actual = format(id, raw, unit);
        if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
        count++;
    }
    public static void main(String[] args) {
        check(GEAR, 1, null, "N");
        check(GEAR, 2, null, "R");
        check(GEAR, 4, null, "P");
        check(GEAR, 8, null, "D");
        check(GEAR, 0, null, "未知");
        check(GEAR, 7, null, "未知");
        check(GEAR, 15, null, "未知");
        check(IGNITION, 3, null, "ACC");
        check(IGNITION, 4, null, "ON");
        check(IGNITION, 5, null, "未知");
        check(ENGINE, 0, null, "停止");
        check(ENGINE, 1, null, "起动中");
        check(ENGINE, 3, null, "运转");
        check(ENGINE, 4, null, "未知");
        check(ENGINE, 8, null, "无效");
        check(BRAKE, false, null, "否");
        check(LOW, true, null, "是");
        check(LOW, 1, null, "未解码");
        check(SPEED, 0, 0, "0 km/h");
        check(SPEED, 60, 1, "60 mph");
        check(SPEED, 60, null, "单位待确认");
        check(STANDARD_SPEED, 10f, null, "36.0 km/h");
        check(STANDARD_SPEED, Float.NaN, null, "无效");
        check(STANDARD_SPEED, 511f, null, "无效");
        check(RANGE, 300, 0, "距离单位待确认");
        check(DOOR, 1, null, "未解码");
        System.out.println(count + " cases passed");
    }
}
