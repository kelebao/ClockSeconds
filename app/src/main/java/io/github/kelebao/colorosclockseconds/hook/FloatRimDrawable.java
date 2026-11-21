package io.github.kelebao.colorosclockseconds.hook;

import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * 悬浮时间窗底座：玻璃体感 + vc385 的四边亮边/角部渐隐。
 *
 * <p>玻璃底层借鉴 Bili Liquid Glass（Apache-2.0），只保留独立 Window 可用的部分：
 * 低浓度染色、竖向弯月 sheen、内侧厚度暗边；真实背景模糊由窗口级 blurBehind 提供。
 * 轮廓高光按用户口径回到 vc385：四边细白描边 + 四角 90° 高亮 + 沿边渐隐尾。</p>
 */
final class FloatRimDrawable extends Drawable {

    /** 玻璃基底染色：约 32%，保留 vc387 的体感。 */
    private static final int TINT_ALPHA = 0x52;
    private static final int SHEEN_TOP = 0x24FFFFFF;
    private static final int SHEEN_MID = 0x00FFFFFF;
    private static final int SHEEN_BOTTOM = 0x14FFFFFF;
    /** 内侧厚度暗边。 */
    private static final int INNER_SHADOW = 0x22000000;

    /** vc385 原值：四边细白描边。 */
    private static final int RIM = 0x4DFFFFFF;
    /** vc385 原值：四角高亮。 */
    private static final int CORNER = 0xC8FFFFFF;
    /** 角部高亮沿边延伸长度 = 圆角半径 × 该系数。 */
    private static final float FADE_LENGTH_FACTOR = 7.0f;
    /** 延伸段前 45% 保持较亮，之后淡出。 */
    private static final float FADE_HOLD = 0.45f;
    /** 延伸段中段亮度。 */
    private static final int FADE_MID = 0x66FFFFFF;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF rect = new RectF();
    private final Path cornerPath = new Path();
    private final float[] fadeLines = new float[8 * 4];
    private final LinearGradient[] fadeShaders = new LinearGradient[8];

    private final float radius;
    private final float stroke;
    private final int tintRgb;
    private int alpha = 255;

    FloatRimDrawable(int baseColor, float radius, float density) {
        this.radius = Math.max(0f, radius);
        this.stroke = Math.max(1f, density * 1.15f);
        this.tintRgb = baseColor & 0x00FFFFFF;

        fillPaint.setDither(true);
        sheenPaint.setDither(true);

        innerShadowPaint.setStyle(Paint.Style.STROKE);
        innerShadowPaint.setStrokeWidth(stroke * 2f);
        innerShadowPaint.setDither(true);
        innerShadowPaint.setMaskFilter(new BlurMaskFilter(Math.max(0.5f, stroke * 0.26f),
                BlurMaskFilter.Blur.NORMAL));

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
        sheenPaint.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                new int[]{SHEEN_TOP, SHEEN_MID, SHEEN_BOTTOM},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        rebuildCornerPath();
        rebuildFadeLines();
    }

    private void rebuildCornerPath() {
        cornerPath.reset();
        float r = radius;
        // 每段 90° 圆弧的包围盒必须以圆角圆心为中心，圆心在 (left+r, top+r) 等位置。
        cornerPath.addArc(rect.left, rect.top, rect.left + 2 * r, rect.top + 2 * r, 180f, 90f);
        cornerPath.addArc(rect.right - 2 * r, rect.top, rect.right, rect.top + 2 * r, 270f, 90f);
        cornerPath.addArc(rect.left, rect.bottom - 2 * r, rect.left + 2 * r, rect.bottom, 90f, 90f);
        cornerPath.addArc(rect.right - 2 * r, rect.bottom - 2 * r, rect.right, rect.bottom, 0f, 90f);
    }

    /** 每角沿相邻两条边各画一条渐变：角端亮，末端全透明。 */
    private void rebuildFadeLines() {
        float r = radius;
        float extend = Math.min(r * FADE_LENGTH_FACTOR,
                Math.min(rect.width(), rect.height()) * 0.34f);
        if (extend <= 0f) {
            extend = 0f;
        }
        float l = rect.left, t = rect.top, rt = rect.right, b = rect.bottom;
        int i = 0;
        i = putFadeLine(i, l + r, t, l + r + extend, t);
        i = putFadeLine(i, l, t + r, l, t + r + extend);
        i = putFadeLine(i, rt - r, t, rt - r - extend, t);
        i = putFadeLine(i, rt, t + r, rt, t + r + extend);
        i = putFadeLine(i, l + r, b, l + r + extend, b);
        i = putFadeLine(i, l, b - r, l, b - r - extend);
        i = putFadeLine(i, rt - r, b, rt - r - extend, b);
        putFadeLine(i, rt, b - r, rt, b - r - extend);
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
        float scale = alpha / 255f;

        // 1) 玻璃基底染色 + 竖向 sheen。
        int tintColor = (TINT_ALPHA << 24) | tintRgb;
        fillPaint.setColor(tintColor);
        fillPaint.setAlpha(Math.round(Color.alpha(tintColor) * scale));
        canvas.drawRoundRect(rect, radius, radius, fillPaint);
        canvas.drawRoundRect(rect, radius, radius, sheenPaint);

        // 2) 圆角内的厚度暗边。
        innerShadowPaint.setColor(INNER_SHADOW);
        innerShadowPaint.setAlpha(Math.round(Color.alpha(INNER_SHADOW) * scale));
        canvas.drawRoundRect(rect, radius, radius, innerShadowPaint);

        // 3) vc385 轮廓：四边细白描边 + 四角高亮 + 沿边渐隐。
        rimPaint.setColor(RIM);
        rimPaint.setAlpha(Math.round(Color.alpha(RIM) * scale));
        canvas.drawRoundRect(rect, radius, radius, rimPaint);

        cornerPaint.setColor(CORNER);
        cornerPaint.setAlpha(Math.round(Color.alpha(CORNER) * scale));
        canvas.drawPath(cornerPath, cornerPaint);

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
    public void setAlpha(int a) {
        this.alpha = Math.max(0, Math.min(255, a));
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fillPaint.setColorFilter(colorFilter);
        sheenPaint.setColorFilter(colorFilter);
        innerShadowPaint.setColorFilter(colorFilter);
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
