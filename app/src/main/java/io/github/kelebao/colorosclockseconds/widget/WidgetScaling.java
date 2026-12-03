package io.github.kelebao.colorosclockseconds.widget;

/** vc559: 桌面组件统一等比缩放，避免宽高分别缩放造成文字压行。 */
public final class WidgetScaling {
    private WidgetScaling() {}

    /** 按“完整装进槽位”取统一比例，宽高不再各自伸缩。 */
    public static float uniform(int widthDp, int heightDp, float designW, float designH) {
        if (widthDp <= 0 || heightDp <= 0 || designW <= 0f || designH <= 0f) return 1f;
        float s = Math.min(widthDp / designW, heightDp / designH);
        return s > 0.01f ? s : 0.01f;
    }

    /** 居中留白（px）：设计画布小于实际槽位时把多出来的空间平均分到两侧。 */
    public static int centerOffsetPx(int totalDp, float designDp, float scale, float density) {
        float used = designDp * scale;
        float free = (totalDp - used) * density * 0.5f;
        return free > 0f ? Math.round(free) : 0;
    }

    /** dp -> px，统一走这里避免各组件四舍五入口径不一致。 */
    public static int px(float dp, float density) {
        return Math.round(dp * density);
    }
}
