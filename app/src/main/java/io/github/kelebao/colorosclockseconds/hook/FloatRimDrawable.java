package io.github.kelebao.colorosclockseconds.hook;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * 悬浮时间窗底座：半透明深色平面 + 一圈均匀的细白亮边，四角稍亮。
 *
 * <p>用户口径（vc370/vc371）：不要 3D、不要方向性高光和内阴影，
 * 就是“贴了一圈亮边”的平面卡：边框四面亮度一致，四个转角再叠一层
 * 角部高光让它看起来更亮。所有描边画在圆角矩形内侧，不改变窗口尺寸、
 * 不拦截触摸，也不影响窗口级背景模糊。</p>
 */
final class FloatRimDrawable extends Drawable {

    /** 四周亮边：只留一点隐约的白，不抢眼。 */
    private static final int RIM = 0x4DFFFFFF;
    /** 角部高光：转角才是重点，明显更亮。 */
    private static final int CORNER = 0xC8FFFFFF;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path cornerPath = new Path();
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
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        float inset = stroke * 0.5f;
        rect.set(bounds.left + inset, bounds.top + inset,
                bounds.right - inset, bounds.bottom - inset);
        rebuildCornerPath();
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
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
