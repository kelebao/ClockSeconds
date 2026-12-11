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
    /** 0 = 跟随绘制画笔；非 0 = 直接指定颜色（渐变 Span 不会作用到 ReplacementSpan 的绘制）。 */
    private final int color;
    /** 渐变起止色（非 0 时日期自己画一条与时间同色的渐变）。 */
    private final int gradStart;
    private final int gradEnd;

    StackedDateSpan(String year, String monthDay, int baseSize, int color,
            int gradStart, int gradEnd) {
        this.year = year;
        this.monthDay = monthDay;
        this.baseSize = baseSize;
        this.color = color;
        this.gradStart = gradStart;
        this.gradEnd = gradEnd;
    }

    private float lineSize() {
        return Math.max(8f, baseSize * 0.60f);
    }

    /** vc773: 真实两行宽度，供 StatClock.onMeasure 的测宽桥使用。 */
    static float measureWidth(Paint basePaint, float appliedSize, String year, String monthDay) {
        Paint p = new Paint(basePaint);
        p.setTextSize(Math.max(8f, appliedSize * 0.60f));
        return Math.max(p.measureText(year), p.measureText(monthDay)) + 2f;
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
        if (gradStart != 0 && gradEnd != 0) {
            // GradientTextSpan 是 CharacterStyle，不会把 shader 传给 ReplacementSpan.draw，
            // 所以日期用同一套起止色自己建一条水平渐变，视觉上和时间走同一色带。
            float w = Math.max(p.measureText(year), p.measureText(monthDay));
            p.setShader(new android.graphics.LinearGradient(x, top, x + w, bottom,
                    gradStart, gradEnd, android.graphics.Shader.TileMode.CLAMP));
        } else if (color != 0) {
            p.setColor(color);
        }
        // vc602: 两行整体视觉中心对齐时间数字中心（时间基线 y，字面中心约 y - 0.36*字号）。
        // 之前按 y 往上只挪了一点点，日期块明显偏低。
        float timeSize = Math.max(1f, paint.getTextSize());
        float shift = 0.36f * timeSize - 0.27f * size;
        float gap = size * 1.05f;
        // vc771: 年份与月/日在各自行内水平居中；占位宽度仍按最长行动态计算，不写死两格。
        float maxW = Math.max(p.measureText(year), p.measureText(monthDay));
        float yearW = p.measureText(year);
        float monthDayW = p.measureText(monthDay);
        canvas.drawText(year, x + (maxW - yearW) / 2f, y - shift - gap / 2f, p);
        canvas.drawText(monthDay, x + (maxW - monthDayW) / 2f, y - shift + gap / 2f, p);
    }
}
