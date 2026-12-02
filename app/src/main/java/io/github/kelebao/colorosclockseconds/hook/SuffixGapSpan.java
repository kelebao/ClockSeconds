package io.github.kelebao.colorosclockseconds.hook;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.style.ReplacementSpan;

/**
 * 零绘制占位 Span：只在状态栏时间后缀前占宽，把后缀推到系统固定槽位右缘。
 *
 * <p>ColorOS 给状态栏时钟分配固定槽位，直接收缩槽位会让时钟消失（vc285），
 * 因此这里不改 View 宽度，只在文字内部补一段不可见宽度。</p>
 */
public final class SuffixGapSpan extends ReplacementSpan {
    private int mWidth;

    public SuffixGapSpan(int width) {
        setWidth(width);
    }

    public void setWidth(int width) {
        mWidth = Math.max(0, width);
    }

    public int getWidth() {
        return mWidth;
    }

    @Override
    public int getSize(Paint paint, CharSequence text, int start, int end,
                       Paint.FontMetricsInt fm) {
        return mWidth;
    }

    @Override
    public void draw(Canvas canvas, CharSequence text, int start, int end,
                     float x, int top, int y, int bottom, Paint paint) {
        // 故意不绘制任何内容：只占宽度。
    }

    /** 纯函数：目标间距 = 槽位宽 - 时间宽 - 后缀宽 - 右侧保留。 */
    public static int computeGap(int slotWidth, float timeWidth, float suffixWidth,
                                 float endPadding) {
        if (slotWidth <= 0) return 0;
        float gap = slotWidth - timeWidth - suffixWidth - Math.max(0f, endPadding);
        if (gap <= 0f) return 0;
        if (gap > slotWidth) return slotWidth;
        return (int) Math.ceil(gap);
    }
}
