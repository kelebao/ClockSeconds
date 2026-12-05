package io.github.kelebao.colorosclockseconds.hook;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.style.ReplacementSpan;

/**
 * vc601：「年月日」模式的前后缀按用户提供的样式两行显示——年份在上、月/日在下。
 *
 * <p>用 ReplacementSpan 而不是真实换行：状态栏时钟普遍是 singleLine，真实换行会被
 * 折成空格，还会把 TextView 撑成两行影响系统布局。本 Span 只占一个字符的宽度，
 * 在原有单行行高内画出两行，不改变视图高度。</p>
 */
final class StackedDateSpan extends ReplacementSpan {
    private final String year;
    private final String monthDay;
    private final int baseSize;

    StackedDateSpan(String year, String monthDay, int baseSize) {
        this.year = year;
        this.monthDay = monthDay;
        this.baseSize = baseSize;
    }

    private float lineSize() {
        return Math.max(8f, baseSize * 0.60f);
    }

    @Override
    public int getSize(Paint paint, CharSequence text, int start, int end,
            Paint.FontMetricsInt fm) {
        Paint p = new Paint(paint);
        p.setTextSize(lineSize());
        return (int) Math.ceil(Math.max(p.measureText(year), p.measureText(monthDay))) + 2;
    }

    @Override
    public void draw(Canvas canvas, CharSequence text, int start, int end,
            float x, int top, int y, int bottom, Paint paint) {
        Paint p = new Paint(paint);
        float size = lineSize();
        p.setTextSize(size);
        canvas.drawText(year, x, y - size * 0.18f, p);
        canvas.drawText(monthDay, x, y + size * 0.88f, p);
    }
}
