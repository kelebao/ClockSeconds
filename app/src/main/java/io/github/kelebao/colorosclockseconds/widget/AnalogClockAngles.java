package io.github.kelebao.colorosclockseconds.widget;

/** 纯时间角度计算：0° 指向 3 点方向，顺时针增加，供 AppWidget 刻度圈角度计算复用。 */
public final class AnalogClockAngles {
    private AnalogClockAngles() {}

    public static float second(long nowMillis) {
        long sec = Math.floorMod(nowMillis / 1000L, 60L);
        long millis = Math.floorMod(nowMillis, 1000L);
        return (float) sec * 6f + (float) millis * 0.006f;
    }

    public static float minute(int hour, int minute, int second) {
        return ((minute % 60) + (second % 60) / 60f) * 6f;
    }

    public static float hour(int hour, int minute, int second) {
        return (((hour % 12) + 12) % 12 + (minute % 60) / 60f
                + (second % 60) / 3600f) * 30f;
    }
}
