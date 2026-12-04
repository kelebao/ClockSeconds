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

    /**
     * vc570/vc571: 槽位纵向富余系数。槽位比设计稿"更高"时返回 >1 的放大系数，
     * 供各组件把字号/内容等比放大以铺满纵向空间；扁槽位恒为 1。vc574 起上限 1.2（1.6 在更方的槽位上内容过大，用户反馈偏肥）。
     * 纯函数：widthDp/heightDp 为实际槽位，designW/designH 为该组件设计画布。
     */
    public static float verticalBoost(int widthDp, int heightDp, float designW, float designH) {
        if (widthDp <= 0 || heightDp <= 0 || designW <= 0f || designH <= 0f) return 1f;
        float scaleW = widthDp / designW;
        float scaleH = heightDp / designH;
        return Math.max(1f, Math.min(1.2f, scaleH / Math.max(scaleW, 0.01f)));
    }

    /**
     * vc580: 上报槽位高度校正。努比亚 NebulaAIOS 报的是可拉伸范围
     * (min 349×108 / max 651×201)，provider 取 min 高度 108 画位图，launcher 却按
     * 实际约 184dp 渲染，fitXY 纵向拉伸约 1.7 倍导致“偏宽/变形”。
     * 当上报宽高比超过 2.5（PHK110 的 2.10 不触发）时用目标比例 1.9 反推高度；
     * 只增不减，保护正常槽位零变化。纯函数。
     */
    public static final float CORRECT_TRIGGER_ASPECT = 2.5f;
    public static final float CORRECT_TARGET_ASPECT = 1.9f;

    public static int correctedHeight(int widthDp, int heightDp) {
        if (widthDp <= 0 || heightDp <= 0) return heightDp;
        float aspect = widthDp / (float) heightDp;
        if (aspect <= CORRECT_TRIGGER_ASPECT) return heightDp;
        int corrected = Math.round(widthDp / CORRECT_TARGET_ASPECT);
        return Math.max(heightDp, corrected);
    }

    /** dp -> px，统一走这里避免各组件四舍五入口径不一致。 */
    public static int px(float dp, float density) {
        return Math.round(dp * density);
    }
}
