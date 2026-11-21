package io.github.kelebao.colorosclockseconds.hook;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * 悬浮时间窗底座：半透明深色平面 + 四角高亮，四边只留一点隐约亮边。
 *
 * <p>用户口径（vc370 → vc372）：
 * <ul>
 *   <li>不要 3D、不要方向性渐变、不要内阴影；</li>
 *   <li>整圈只留“一点点亮”，不抢眼；</li>
 *   <li>四角才是高亮重点，而且高亮要“长一些”，顺着四条边延伸出去，末端淡化成透明。</li>
 * </ul>
 * 实现：圆角处 90° 实色圆弧 + 每角向相邻两条边各延伸一段线性渐变（角端不透明 → 末端全透明），
 * 四边再叠一层很淡的整圈描边兜住轮廓。所有描边画在圆角矩形内侧，不改变窗口尺寸、
 * 不拦截触摸，也不影响窗口级背景模糊。</p>
 */
final class FloatRimDrawable extends Drawable {

    /** 四边：只留一点隐约的白，几乎看不出来。 */
    private static final int RIM = 0x4DFFFFFF;
    /** 转角圆弧：高亮重点。 */
    private static final int CORNER = 0xC8FFFFFF;
    /** 角部高亮沿边延伸的长度 = 圆角半径 × 该系数（越大高光越长）。 */
    private static final float FADE_LENGTH_FACTOR = 7.0f;
    /** 延伸段在整段长度的前 45% 保持较亮，之后才开始明显淡出。 */
    private static final float FADE_HOLD = 0.45f;
    /** 延伸段中段的亮度（角端 → 中段 → 透明）。 */
    private static final int FADE_MID = 0x66FFFFFF;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** 角部延伸段：每角 2 条（横边 / 竖边），共 8 条，各自一条线性渐变。 */
    private final Paint fadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path cornerPath = new Path();
    private final float[] fadeLines = new float[8 * 4];
    private final LinearGradient[] fadeShaders = new LinearGradient[8];
    private final float radius;
    private final float stroke;
    private final int baseColor;
    private int alpha = 255;

    FloatRimDrawable(int baseColor, float radius, float density) {
        this.baseColor = baseColor;
        this.radius = Math.max(0f, radius);
        this.stroke = Math.max(1f, density * 1.15f);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setDither(true);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(stroke * 1.15f);
        rimPaint.setDither(true);
        cornerPaint.setStyle(Paint.Style.STROKE);
        cornerPaint.setStrokeWidth(stroke * 1.15f);
        cornerPaint.setDither(true);
        fadePaint.setStyle(Paint.Style.STROKE);
        fadePaint.setStrokeWidth(stroke * 1.15f);
        fadePaint.setDither(true);
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        float inset = stroke * 0.5f;
        rect.set(bounds.left + inset, bounds.top + inset,
                bounds.right - inset, bounds.bottom - inset);
        rebuildCornerPath();
        rebuildFadeLines();
    }

    private void rebuildCornerPath() {
        cornerPath.reset();
        // 每段 90° 圆弧的包围盒必须是以「圆角圆心」为中心的 2r×2r 正方形；
        // 圆心在 (left+r, top+r) 等位置，不是矩形角点本身。
        float r = radius;
        // 左上
        cornerPath.addArc(rect.left, rect.top, rect.left + 2 * r, rect.top + 2 * r, 180f, 90f);
        // 右上
        cornerPath.addArc(rect.right - 2 * r, rect.top, rect.right, rect.top + 2 * r, 270f, 90f);
        // 左下
        cornerPath.addArc(rect.left, rect.bottom - 2 * r, rect.left + 2 * r, rect.bottom, 90f, 90f);
        // 右下
        cornerPath.addArc(rect.right - 2 * r, rect.bottom - 2 * r, rect.right, rect.bottom, 0f, 90f);
    }

    /**
     * 角部高亮沿四条边延伸：每个角在相邻两条边上各画一段，
     * 从圆角端点（亮）线性淡出到末端（透明），让高光“长一些”且有收尾。
     */
    private void rebuildFadeLines() {
        float r = radius;
        float extend = Math.min(r * FADE_LENGTH_FACTOR,
                Math.min(rect.width(), rect.height()) * 0.34f);
        if (extend <= 0f) {
            extend = 0f;
        }
        float l = rect.left, t = rect.top, rt = rect.right, b = rect.bottom;
        int i = 0;
        // 左上：向右延伸 + 向下延伸
        i = putFadeLine(i, l + r, t, l + r + extend, t);
        i = putFadeLine(i, l, t + r, l, t + r + extend);
        // 右上：向左延伸 + 向下延伸
        i = putFadeLine(i, rt - r, t, rt - r - extend, t);
        i = putFadeLine(i, rt, t + r, rt, t + r + extend);
        // 左下：向右延伸 + 向上延伸
        i = putFadeLine(i, l + r, b, l + r + extend, b);
        i = putFadeLine(i, l, b - r, l, b - r - extend);
        // 右下：向左延伸 + 向上延伸
        i = putFadeLine(i, rt - r, b, rt - r - extend, b);
        i = putFadeLine(i, rt, b - r, rt, b - r - extend);
    }

    private int putFadeLine(int index, float x0, float y0, float x1, float y1) {
        int o = index * 4;
        fadeLines[o] = x0;
        fadeLines[o + 1] = y0;
        fadeLines[o + 2] = x1;
        fadeLines[o + 3] = y1;
        fadeShaders[index] = new LinearGradient(x0, y0, x1, y1,
                new int[]{CORNER, FADE_MID, 0x00FFFFFF},
                new float[]{0f, FADE_HOLD, 1f}, Shader.TileMode.CLAMP);
        return index + 1;
    }

    @Override
    public void draw(Canvas canvas) {
        if (rect.isEmpty()) {
            return;
        }
        int baseAlpha = (int) (Color.alpha(baseColor) * (alpha / 255f));
        fillPaint.setColor(baseColor);
        fillPaint.setAlpha(baseAlpha);

        canvas.drawRoundRect(rect, radius, radius, fillPaint);

        // 注意：setAlpha 会覆盖颜色里自带的 alpha，必须把常量 alpha 乘回去，
        // 否则 RIM/CORNER 会变成整条不透明纯白（vc371 真机首版就是这个现象）。
        rimPaint.setColor(RIM);
        rimPaint.setAlpha(Math.round(Color.alpha(RIM) * (alpha / 255f)));
        canvas.drawRoundRect(rect, radius, radius, rimPaint);

        cornerPaint.setColor(CORNER);
        cornerPaint.setAlpha(Math.round(Color.alpha(CORNER) * (alpha / 255f)));
        canvas.drawPath(cornerPath, cornerPaint);

        // 角部延伸段：shader 自带 alpha，paint 的 alpha 只做整体透明度调制。
        fadePaint.setAlpha(alpha);
        for (int i = 0; i < fadeShaders.length; i++) {
            LinearGradient g = fadeShaders[i];
            if (g == null) {
                continue;
            }
            int o = i * 4;
            fadePaint.setShader(g);
            canvas.drawLine(fadeLines[o], fadeLines[o + 1],
                    fadeLines[o + 2], fadeLines[o + 3], fadePaint);
        }
        fadePaint.setShader(null);
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = Math.max(0, Math.min(255, alpha));
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fillPaint.setColorFilter(colorFilter);
        rimPaint.setColorFilter(colorFilter);
        cornerPaint.setColorFilter(colorFilter);
        fadePaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
