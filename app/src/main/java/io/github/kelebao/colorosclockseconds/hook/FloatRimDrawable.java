package io.github.kelebao.colorosclockseconds.hook;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * 悬浮时间窗底座：半透明深色 + 3D 质感边缘光影。
 *
 * <p>参考用户给的 3D 卡片：顶边和左上角有一层冷白高光，底边和右下角有很轻的内阴影，
 * 让半透明底座看起来像一块有厚度的玻璃，而不是一张纯色贴纸。光影由“宽柔光 + 细亮边”
 * 两层组成：宽柔光负责厚度，细亮边负责玻璃切口，二者都画在圆角内部，不改变窗口尺寸、
 * 不拦截触摸，也不影响原有的窗口级模糊。</p>
 */
final class FloatRimDrawable extends Drawable {

    private static final int RIM_TOP = 0x82DCEBFF;
    private static final int RIM_UPPER = 0x30E8F2FF;
    private static final int RIM_MID = 0x0AFFFFFF;
    private static final int RIM_BOTTOM = 0x3CFFFFFF;
    private static final int CORNER_TOP = 0x60E8F2FF;
    private static final int CORNER_MID = 0x18FFFFFF;
    private static final int CORNER_END = 0x00FFFFFF;
    private static final int GLOW_TOP = 0x2CCFE4FF;
    private static final int GLOW_MID = 0x0EFFFFFF;
    private static final int GLOW_END = 0x00FFFFFF;
    private static final int SHADOW_END = 0x40000000;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF glowRect = new RectF();
    private final RectF innerRect = new RectF();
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
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(stroke * 3.6f);
        glowPaint.setDither(true);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(stroke * 1.15f);
        rimPaint.setDither(true);
        cornerPaint.setStyle(Paint.Style.STROKE);
        cornerPaint.setStrokeWidth(stroke * 1.15f);
        cornerPaint.setDither(true);
        innerPaint.setStyle(Paint.Style.STROKE);
        innerPaint.setStrokeWidth(stroke * 2.0f);
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        float inset = stroke * 0.5f;
        rect.set(bounds.left + inset, bounds.top + inset,
                bounds.right - inset, bounds.bottom - inset);
        float glowInset = stroke * 1.8f;
        glowRect.set(rect.left + glowInset, rect.top + glowInset,
                rect.right - glowInset, rect.bottom - glowInset);
        float innerInset = stroke * 1.6f;
        innerRect.set(rect.left + innerInset, rect.top + innerInset,
                rect.right - innerInset, rect.bottom - innerInset);

        // 顶亮、中段几乎透明、底部再轻微回亮：像玻璃边缘被环境光扫过。
        rimPaint.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                new int[]{RIM_TOP, RIM_UPPER, RIM_MID, RIM_BOTTOM},
                new float[]{0f, 0.16f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        // 左上角额外一层斜向高光，让高光有方向感，而不是均匀描边。
        cornerPaint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                new int[]{CORNER_TOP, CORNER_MID, CORNER_END},
                new float[]{0f, 0.38f, 0.78f}, Shader.TileMode.CLAMP));
        // 宽一点的柔光层：让边缘高光有厚度，不是一根细描边。
        glowPaint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                new int[]{GLOW_TOP, GLOW_MID, GLOW_END},
                new float[]{0f, 0.42f, 0.80f}, Shader.TileMode.CLAMP));
        // 右下内阴影：只压底部约一半，避免把整块底座压脏。
        innerPaint.setShader(new LinearGradient(rect.left, rect.top + rect.height() * 0.42f,
                rect.right, rect.bottom,
                new int[]{0x00000000, 0x00000000, SHADOW_END},
                new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas canvas) {
        if (rect.isEmpty()) {
            return;
        }
        int baseAlpha = (int) (Color.alpha(baseColor) * (alpha / 255f));
        fillPaint.setColor(baseColor);
        fillPaint.setAlpha(baseAlpha);
        glowPaint.setAlpha(alpha);
        rimPaint.setAlpha(alpha);
        cornerPaint.setAlpha(alpha);
        innerPaint.setAlpha(alpha);

        canvas.drawRoundRect(rect, radius, radius, fillPaint);
        float glowRadius = Math.max(0f, radius - stroke * 1.8f);
        canvas.drawRoundRect(glowRect, glowRadius, glowRadius, glowPaint);
        canvas.drawRoundRect(rect, radius, radius, rimPaint);
        canvas.drawRoundRect(rect, radius, radius, cornerPaint);
        float innerRadius = Math.max(0f, radius - stroke * 1.6f);
        canvas.drawRoundRect(innerRect, innerRadius, innerRadius, innerPaint);
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = Math.max(0, Math.min(255, alpha));
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fillPaint.setColorFilter(colorFilter);
        glowPaint.setColorFilter(colorFilter);
        rimPaint.setColorFilter(colorFilter);
        cornerPaint.setColorFilter(colorFilter);
        innerPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
