package io.github.kelebao.colorosclockseconds.widget;

import android.graphics.Paint;
import android.graphics.Typeface;

/**
 * vc560: 字体样式自适应共享工具。
 *
 * <p>五个桌面组件的文字都用 {@code Typeface.create("sans-serif", ...)} 自绘，
 * 会跟随用户在 ColorOS 里切换的字体样式。个性化字体的字形宽高与默认字体不同，
 * 固定槽位装不下时会把右侧元素挤出裁掉（海岸票天气图标消失的根因）。</p>
 *
 * <p>统一策略（用户选定 shrink）：按实测字形宽度线性缩小字号，把内容塞进原槽位，
 * 布局位置不变。{@link #shrinkFactor} 为纯函数，便于单测；
 * {@link #fitText} 在真实 {@link Paint} 上应用。</p>
 */
final class WidgetTextFit {

    /** 最小保留比例：低于此比例不再缩（极端字体下宁可轻微溢出也不缩成不可读）。 */
    static final float MIN_FACTOR = 0.55f;

    private static volatile String sSig;

    private WidgetTextFit() {
    }

    /**
     * 纯函数：natural 宽度在 maxWidth 槽位内需要的缩放系数。
     *
     * @param natural   实测内容宽度（&gt;0）
     * @param maxWidth  槽位可用宽度（&gt;0）
     * @param minFactor 下限系数
     * @return 1 表示无需缩放；否则返回 max(minFactor, maxWidth/natural)
     */
    static float shrinkFactor(float natural, float maxWidth, float minFactor) {
        if (natural <= 0f || maxWidth <= 0f || natural <= maxWidth) return 1f;
        return Math.max(minFactor, maxWidth / natural);
    }

    /**
     * 按槽位约束字号：实测宽度超过 maxWidthPx 时按比例缩小 paint 的字号
     * （最低缩到原字号的 55%）。letterSpacing 应在调用前设置，保证实测准确。
     */
    static void fitText(Paint paint, String text, float maxWidthPx) {
        if (paint == null || text == null || text.isEmpty() || maxWidthPx <= 0f) return;
        float factor = shrinkFactor(paint.measureText(text), maxWidthPx, MIN_FACTOR);
        if (factor < 1f) paint.setTextSize(paint.getTextSize() * factor);
    }

    /**
     * 当前默认字体的轻量指纹：两条采样串（常规 + condensed）在 100px 字号下的实测宽度。
     * 字体样式切换后指纹变化，调用方把它拼进位图缓存键即可让旧缓存自动失效。
     */
    static String fontSignature() {
        String sig = sSig;
        if (sig == null) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            p.setTextSize(100f);
            Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
            q.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
            q.setTextSize(100f);
            sig = Float.toString(p.measureText("il1米四O0.:8"))
                    + "/" + Float.toString(q.measureText("il1米四O0.:8"));
            sSig = sig;
        }
        return sig;
    }
}
