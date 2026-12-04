package io.github.kelebao.colorosclockseconds.widget;

/** vc578: 扁格子（槽位比设计稿宽得多）横向重排的共享判定与系数。 */
public final class WidgetWideSlot {
    private WidgetWideSlot() {}

    /**
     * 槽位纵横比 ÷ 设计画布纵横比，>1 表示槽位比设计稿更宽（扁）。
     * NX741J 实测 349×108：绿意 1.363、秋树 1.69、天气 1.52；PHK110 346×165 全部 ≈1.0~1.1。
     * 阈值 1.34：正好卡在海岸票(1.317，保持居中)与绿意(1.363，触发重排)之间。
     */
    public static final float THRESHOLD = 1.34f;

    /** 槽位是否比设计稿明显更宽（扁格子），触发横向重排。纯函数。 */
    public static boolean isWideSlot(int widthDp, int heightDp, float designW, float designH) {
        return wideFactor(widthDp, heightDp, designW, designH) > THRESHOLD;
    }

    /**
     * 槽位相对设计稿的「扁度」：槽位宽高比 ÷ 设计稿宽高比。
     * ≥1 槽位比设计稿宽；<1 槽位比设计稿窄（高瘦）。纯函数。
     * 宽高可用 dp 或像素（比值无量纲，两种单位结果一致）。
     */
    public static float wideFactor(float width, float height, float designW, float designH) {
        if (width <= 0f || height <= 0f || designW <= 0f || designH <= 0f) return 1f;
        float slotAspect = width / height;
        float designAspect = designW / designH;
        if (designAspect <= 0f) return 1f;
        return slotAspect / designAspect;
    }

    /**
     * 横向拉开系数封顶：NX741J 实测 1.36~1.69，极端扁槽封顶 1.8，
     * 避免左端表盘与右端文字拉得过散。
     */
    public static float spreadFactor(float wideFactor) {
        if (wideFactor <= 1f) return 1f;
        return Math.min(wideFactor, 1.8f);
    }

    /**
     * vc578: 扁格子下主时间字号的放大系数（仅天气时钟使用）。
     * 阈值内恒为 1（正常槽位零变化）；超过阈值从 1 线性爬升（斜率 1.6），
     * 在 NX741J 的 1.52 处约 1.29、封顶 1.3。字号放大仍受 textBitmap 按列宽收缩保护。
     */
    public static float spreadTextFactor(float wideFactor) {
        if (wideFactor <= THRESHOLD) return 1f;
        float f = 1f + (wideFactor - THRESHOLD) * 1.6f;
        return Math.max(1f, Math.min(1.3f, f));
    }

    /** vc579: 扁格子重排时左侧内容的最小内衬（dp）。 */
    public static final float LEFT_INSET_DP = 8f;

    /**
     * vc579: 扁格子重排的左内衬像素值。
     * vc578 直接贴左缘，用户反馈「14」与刻度盘像被切掉；留 8dp 即可视作安全边距。
     * 密度异常时按 1x 处理，保证返回非负。纯函数。
     */
    public static int leftInsetPx(float density) {
        float d = density > 0f && !Float.isNaN(density) ? density : 1f;
        return Math.max(0, Math.round(LEFT_INSET_DP * d));
    }
}
