package io.github.kelebao.colorosclockseconds.hook;

/**
 * vc475：图标渐变周期平铺的纯数学工具。
 *
 * <p>时钟文字用 GradientTextSpan 把「一个完整色带」压缩在文字宽度内；图标侧现在把同一宽度
 * 当作周期，用 {@code TileMode.MIRROR} 平铺整排（0..1 正向、1..2 反向）。这里只做相位换算，
 * 不依赖 Android，便于单测锁行为。</p>
 */
public final class GradientPeriodMath {

    private GradientPeriodMath() {
    }

    /** 无周期（vc474 行为）：按整段长度线性归一化并夹到 [0,1]。 */
    public static float linearPhase(float dx, float span) {
        if (span <= 0f) return 0f;
        return clamp(dx / span);
    }

    /**
     * MIRROR 平铺相位：沿渐变轴的距离 dx 按 period 折回。
     * 0..period 映射 0..1，period..2*period 反向映射 1..0，之后循环。
     */
    public static float mirrorPhase(float dx, float period) {
        if (period <= 0f) return 0f;
        float t = dx / period;
        t -= 2f * (float) Math.floor(t / 2f);
        if (t > 1f) t = 2f - t;
        return clamp(t);
    }

    private static float clamp(float v) {
        if (v < 0f) return 0f;
        if (v > 1f) return 1f;
        return v;
    }
}
