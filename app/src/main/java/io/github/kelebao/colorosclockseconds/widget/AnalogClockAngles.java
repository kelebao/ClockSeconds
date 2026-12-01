package io.github.kelebao.colorosclockseconds.widget;

/** 纯时间角度计算：0° 指向 3 点方向，顺时针增加，供 AppWidget 刻度圈角度计算复用。 */
public final class AnalogClockAngles {
    private AnalogClockAngles() {}

    public static float second(long nowMillis) {
        long sec = Math.floorMod(nowMillis / 1000L, 60L);
        long millis = Math.floorMod(nowMillis, 1000L);
        return (float) sec * 6f + (float) millis * 0.006f;
    }

    /** 外圈秒刻度盘角度：每秒 6°，60 秒一圈；毫秒插值保证圆顺。 */
    public static float secondScale(long nowMillis) {
        return second(nowMillis);
    }

    /** 分钟盘粗线编号：5分=1、10分=2、…、55分=11、0/60分=12。 */
    public static int majorTickLabel(int tick) {
        if (tick < 0 || tick >= 60 || tick % 5 != 0) {
            throw new IllegalArgumentException("not a major minute tick: " + tick);
        }
        return tick == 0 ? 12 : tick / 5;
    }

    /** 分钟刻度盘角度：当前分钟对准固定读点，秒与毫秒只做连续插值。 */
    public static float minuteScale(long nowMillis) {
        long minute = Math.floorMod(nowMillis / 60000L, 60L);
        long second = Math.floorMod(nowMillis / 1000L, 60L);
        long millis = Math.floorMod(nowMillis, 1000L);
        return ((minute % 60) + second / 60f + millis / 60000f) * 6f;
    }

    public static float minute(int hour, int minute, int second) {
        return ((minute % 60) + (second % 60) / 60f) * 6f;
    }

    public static float hour(int hour, int minute, int second) {
        return (((hour % 12) + 12) % 12 + (minute % 60) / 60f
                + (second % 60) / 3600f) * 30f;
    }
}
