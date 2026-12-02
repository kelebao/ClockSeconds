package io.github.kelebao.colorosclockseconds.settings;

import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;

/** vc554：工具条配色的纯计算部分，便于 JVM 单测。 */
public final class ToolbarTint {
    private ToolbarTint() { }

    /** 返回 normal / pressed / disabled 三个颜色。 */
    public static int[] colorsFor(int base, int background) {
        int normal = ClockSecondsConfig.adaptColorAgainst(base, background, 3.0f);
        int pressed = ClockSecondsConfig.adaptColorAgainst(base, background, 4.5f);
        int disabled = withAlpha(normal, 0x66);
        return new int[]{normal, pressed, disabled};
    }

    public static float contrastRatio(int a, int b) {
        float la = ClockSecondsConfig.relativeLuminance(a);
        float lb = ClockSecondsConfig.relativeLuminance(b);
        return (Math.max(la, lb) + 0.05f) / (Math.min(la, lb) + 0.05f);
    }

    public static int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }
}
