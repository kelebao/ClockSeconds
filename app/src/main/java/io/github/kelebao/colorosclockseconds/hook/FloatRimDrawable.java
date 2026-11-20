package io.github.kelebao.colorosclockseconds.hook;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.animation.LinearInterpolator;

/**
 * 悬浮时间窗底座：液态玻璃质感。
 *
 * <p>API 33+ 使用 AGSL RuntimeShader 做一层程序化玻璃：圆角矩形 SDF 覆盖率、边缘法线、
 * 左上/右下双瓣镜面高光、沿边缘的冷色色散、底部内阴影和缓慢流动的液态高光。
 * 它不采样窗口背后的内容（悬浮窗是独立 Window，Drawable 拿不到其他窗口的纹理），
 * 但窗口本身已通过 {@code WindowManager.LayoutParams.setBlurBehindRadius} 做背景模糊，
 * 所以半透明玻璃层下面看到的就是真实模糊后的桌面。</p>
 *
 * <p>API 33 以下或 AGSL 编译失败时回退到原来的多层 Canvas 渐变，不会崩溃。</p>
 */
final class FloatRimDrawable extends Drawable {

    private static final int RIM_TOP = 0x94E6F3FF;
    private static final int RIM_UPPER = 0x34E8F2FF;
    private static final int RIM_MID = 0x0AFFFFFF;
    private static final int RIM_BOTTOM = 0x38FFFFFF;
    private static final int CORNER_TOP = 0x8AFFFFFF;
    private static final int CORNER_MID = 0x22FFFFFF;
    private static final int CORNER_END = 0x00FFFFFF;
    private static final int GLOW_TOP = 0x30CFE4FF;
    private static final int GLOW_MID = 0x10FFFFFF;
    private static final int GLOW_END = 0x00FFFFFF;
    private static final int SHEEN_TOP_LEFT = 0x38FFFFFF;
    private static final int SHEEN_TOP_RIGHT = 0x16FFFFFF;
    private static final int SHEEN_FADE = 0x06FFFFFF;
    private static final int BEVEL_TOP = 0x22FFFFFF;
    private static final int BEVEL_BOTTOM = 0x5C000000;
    private static final int SHADOW_END = 0x3C000000;

    /**
     * 液态玻璃着色器。输出预乘 alpha；形状外 alpha=0，不需要 Canvas 裁剪。
     *
     * <p>坐标：coord 是 Drawable 本地坐标（左上角 0,0），p 以中心为原点。
     * 高光方向固定为左上光源；右下的第二瓣模拟玻璃内壁反射。</p>
     */
    private static final String LENS_AGSL =
            "uniform float2 uSize;\n" +
            "uniform float uRadius;\n" +
            "uniform float uStroke;\n" +
            "uniform float uAlpha;\n" +
            "uniform float uTime;\n" +
            "uniform float3 uTint;\n" +
            "\n" +
            "float sdRoundRect(float2 p, float2 b, float r) {\n" +
            "    float2 q = abs(p) - b + r;\n" +
            "    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;\n" +
            "}\n" +
            "\n" +
            "half4 main(float2 coord) {\n" +
            "    float2 p = coord - uSize * 0.5;\n" +
            "    float2 halfSize = max(uSize * 0.5 - uStroke * 0.5, float2(1.0));\n" +
            "    float d = sdRoundRect(p, halfSize, uRadius);\n" +
            "    float cov = clamp(0.5 - d, 0.0, 1.0);\n" +
            "    if (cov <= 0.001) {\n" +
            "        return half4(0.0);\n" +
            "    }\n" +
            "\n" +
            "    // SDF 数值梯度 -> 屏幕空间外法线\n" +
            "    float2 n = float2(\n" +
            "        sdRoundRect(p + float2(1.0, 0.0), halfSize, uRadius) -\n" +
            "        sdRoundRect(p - float2(1.0, 0.0), halfSize, uRadius),\n" +
            "        sdRoundRect(p + float2(0.0, 1.0), halfSize, uRadius) -\n" +
            "        sdRoundRect(p - float2(0.0, 1.0), halfSize, uRadius));\n" +
            "    float nLen = length(n);\n" +
            "    n = nLen > 0.0001 ? n / nLen : float2(0.0, -1.0);\n" +
            "\n" +
            "    float inside = max(-d, 0.0);\n" +
            "    float rimW = max(uStroke * 10.0, 12.0);\n" +
            "    float rim = 1.0 - smoothstep(0.0, rimW, inside);\n" +
            "\n" +
            "    // 左上主光源 + 右下内壁反射；pow 4.0 让亮边只出现在迎光的一小段\n" +
            "    float2 lightDir = normalize(float2(-0.55, -0.83));\n" +
            "    float front = pow(max(dot(n, lightDir), 0.0), 4.0);\n" +
            "    float back = pow(max(dot(n, -lightDir), 0.0), 4.0);\n" +
            "    float liquid = 0.5 + 0.5 * sin(n.x * 3.7 + n.y * 2.9 + uTime * 0.85);\n" +
            "    float hair = exp(-pow(inside / max(uStroke * 0.9, 1.0), 2.0));\n" +
            "    float flow = pow(0.5 + 0.5 * sin(n.x * 6.0 + n.y * 4.5 + uTime * 1.1), 8.0);\n" +
            "    float spec = (front * (0.95 + 0.25 * flow) + back * 0.30) * rim\n" +
            "               + hair * (0.06 + 0.44 * max(front, back));\n" +
            "\n" +
            "    // 色散：迎光侧偏冷青，背光侧偏暖紫，只贴在边缘\n" +
            "    float cool = max(dot(n, float2(-0.7, -0.7)), 0.0) * rim;\n" +
            "    float warm = max(dot(n, float2(0.7, 0.7)), 0.0) * rim;\n" +
            "    float3 fringe = float3(0.62, 0.78, 1.0) * cool * 0.12\n" +
            "                 + float3(1.0, 0.78, 0.62) * warm * 0.09;\n" +
            "\n" +
            "    // 玻璃本体：上浅下深，底部右侧压一道内阴影\n" +
            "    float v = clamp(p.y / max(halfSize.y, 1.0) * 0.5 + 0.5, 0.0, 1.0);\n" +
            "    float3 fill = uTint * mix(0.66, 1.18, v) + float3(0.01, 0.025, 0.045) * (1.0 - v);\n" +
            "    float br = smoothstep(0.0, 1.0, dot(normalize(p + float2(0.001, 0.001)),\n" +
            "            normalize(float2(0.76, 0.65)))) * rim;\n" +
            "    fill *= 1.0 - 0.26 * br;\n" +
            "    float bevelShade = exp(-pow((inside - uStroke * 3.0) / max(uStroke * 1.8, 1.0), 2.0)) * 0.14;\n" +
            "    fill *= 1.0 - bevelShade;\n" +
            "\n" +
            "    // 缓慢斜向扫光 + 贴边流动焦散，制造“液态”而不是静态描边\n" +
            "    float sweep = sin(uTime * 0.45) * 0.34;\n" +
            "    float diag = (p.x * 0.72 + p.y * 0.48) / max(uSize.x, 1.0);\n" +
            "    float sheen = exp(-pow((diag - sweep) / 0.14, 2.0)) * 0.035;\n" +
            "    float caustic = rim * (0.5 + 0.5 * sin(p.x * 0.055 + p.y * 0.043 + uTime * 0.7)) * 0.060;\n" +
            "\n" +
            "    float2 tl = p + halfSize * 0.86;\n" +
            "    float cornerTL = exp(-dot(tl, tl) / pow(max(uSize.x * 0.20, 1.0), 2.0)) * 0.22;\n" +
            "    float2 brc = p - halfSize * 0.82;\n" +
            "    float cornerBR = exp(-dot(brc, brc) / pow(max(uSize.x * 0.24, 1.0), 2.0)) * 0.10;\n" +
            "    float3 col = fill + fringe + float3(spec) + float3(sheen + caustic)\n" +
            "               + float3(0.68, 0.82, 1.0) * cornerTL\n" +
            "               + float3(1.0, 0.86, 0.72) * cornerBR;\n" +
            "    col = clamp(col, float3(0.0), float3(1.0));\n" +
            "    float edgeA = mix(uAlpha, 0.94, clamp(max(rim * 0.8, hair), 0.0, 1.0));\n" +
            "    float a = edgeA * cov;\n" +
            "    return half4(half3(col * a), half(a));\n" +
            "}\n";

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bevelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF glowRect = new RectF();
    private final RectF bevelRect = new RectF();
    private final RectF innerRect = new RectF();
    private final RectF sheenInnerRect = new RectF();
    private final Path sheenPath = new Path();
    private final float radius;
    private final float stroke;
    private final float density;
    private final int baseColor;
    private int alpha = 255;
    private GlassShader glass;
    private ValueAnimator animator;
    private float time;
    private long lastFrameMs;

    FloatRimDrawable(int baseColor, float radius, float density) {
        this.baseColor = baseColor;
        this.radius = Math.max(0f, radius);
        this.density = Math.max(0.5f, density);
        this.stroke = Math.max(1f, this.density * 1.15f);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setDither(true);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(stroke * 3.6f);
        glowPaint.setDither(true);
        sheenPaint.setStyle(Paint.Style.FILL);
        sheenPaint.setDither(true);
        bevelPaint.setStyle(Paint.Style.STROKE);
        bevelPaint.setStrokeWidth(stroke * 1.5f);
        bevelPaint.setDither(true);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(stroke * 1.15f);
        rimPaint.setDither(true);
        cornerPaint.setStyle(Paint.Style.STROKE);
        cornerPaint.setStrokeWidth(stroke * 1.15f);
        cornerPaint.setDither(true);
        innerPaint.setStyle(Paint.Style.STROKE);
        innerPaint.setStrokeWidth(stroke * 2.0f);
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                glass = new Api33Glass();
                shaderPaint.setShader(glass.shader());
            } catch (Throwable ignored) {
                glass = null;
            }
        }
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        float inset = stroke * 0.5f;
        rect.set(bounds.left + inset, bounds.top + inset,
                bounds.right - inset, bounds.bottom - inset);
        float glowInset = stroke * 1.8f;
        glowRect.set(rect.left + glowInset, rect.top + glowInset,
                rect.right - glowInset, rect.bottom - glowInset);
        float bevelInset = stroke * 1.9f;
        bevelRect.set(rect.left + bevelInset, rect.top + bevelInset,
                rect.right - bevelInset, rect.bottom - bevelInset);
        float sheenBand = stroke * 6.0f;
        sheenInnerRect.set(rect.left + sheenBand, rect.top + sheenBand,
                rect.right - sheenBand, rect.bottom - sheenBand);
        sheenPath.reset();
        sheenPath.setFillType(Path.FillType.EVEN_ODD);
        sheenPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
        float sheenInnerRadius = Math.max(0f, radius - sheenBand);
        sheenPath.addRoundRect(sheenInnerRect, sheenInnerRadius, sheenInnerRadius,
                Path.Direction.CCW);
        float innerInset = stroke * 1.6f;
        innerRect.set(rect.left + innerInset, rect.top + innerInset,
                rect.right - innerInset, rect.bottom - innerInset);

        // 回退路径：顶亮、中段几乎透明、底部再轻微回亮。
        rimPaint.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                new int[]{RIM_TOP, RIM_UPPER, RIM_MID, RIM_BOTTOM},
                new float[]{0f, 0.16f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        cornerPaint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                new int[]{CORNER_TOP, CORNER_MID, CORNER_END},
                new float[]{0f, 0.38f, 0.78f}, Shader.TileMode.CLAMP));
        glowPaint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                new int[]{GLOW_TOP, GLOW_MID, GLOW_END},
                new float[]{0f, 0.42f, 0.80f}, Shader.TileMode.CLAMP));
        sheenPaint.setShader(new RadialGradient(
                rect.left + rect.width() * 0.08f,
                rect.top + rect.height() * 0.06f,
                Math.max(rect.width(), rect.height()) * 0.62f,
                new int[]{SHEEN_TOP_LEFT, SHEEN_FADE, 0x00FFFFFF},
                new float[]{0f, 0.38f, 1f}, Shader.TileMode.CLAMP));
        bevelPaint.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                new int[]{BEVEL_TOP, 0x00FFFFFF, 0x00000000, BEVEL_BOTTOM},
                new float[]{0f, 0.26f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        innerPaint.setShader(new LinearGradient(rect.left, rect.top + rect.height() * 0.42f,
                rect.right, rect.bottom,
                new int[]{0x00000000, 0x00000000, SHADOW_END},
                new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP));

        updateShaderUniforms();
    }

    private void updateShaderUniforms() {
        if (glass == null) {
            return;
        }
        float w = Math.max(1f, rect.width());
        float h = Math.max(1f, rect.height());
        glass.set("uSize", w, h);
        glass.set("uRadius", Math.min(radius, Math.min(w, h) * 0.5f));
        glass.set("uStroke", stroke);
        glass.set("uAlpha", (alpha / 255f) * (Color.alpha(baseColor) / 255f));
        glass.set("uTime", time);
        glass.set("uTint",
                Color.red(baseColor) / 255f,
                Color.green(baseColor) / 255f,
                Color.blue(baseColor) / 255f);
    }

    @Override
    public void draw(Canvas canvas) {
        if (rect.isEmpty()) {
            return;
        }
        if (glass != null) {
            glass.set("uTime", time);
            canvas.save();
            canvas.translate(rect.left, rect.top);
            canvas.drawRect(0f, 0f, rect.width(), rect.height(), shaderPaint);
            canvas.restore();
            return;
        }
        drawFallback(canvas);
    }

    private void drawFallback(Canvas canvas) {
        int baseAlpha = (int) (Color.alpha(baseColor) * (alpha / 255f));
        fillPaint.setColor(baseColor);
        fillPaint.setAlpha(baseAlpha);
        glowPaint.setAlpha(alpha);
        sheenPaint.setAlpha(alpha);
        bevelPaint.setAlpha(alpha);
        rimPaint.setAlpha(alpha);
        cornerPaint.setAlpha(alpha);
        innerPaint.setAlpha(alpha);

        canvas.drawRoundRect(rect, radius, radius, fillPaint);
        canvas.drawPath(sheenPath, sheenPaint);
        sheenPaint.setShader(new RadialGradient(
                rect.right - rect.width() * 0.06f,
                rect.top + rect.height() * 0.10f,
                Math.max(rect.width(), rect.height()) * 0.34f,
                new int[]{SHEEN_TOP_RIGHT, 0x00FFFFFF},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawPath(sheenPath, sheenPaint);
        float glowRadius = Math.max(0f, radius - stroke * 1.8f);
        canvas.drawRoundRect(glowRect, glowRadius, glowRadius, glowPaint);
        float bevelRadius = Math.max(0f, radius - stroke * 1.9f);
        canvas.drawRoundRect(bevelRect, bevelRadius, bevelRadius, bevelPaint);
        canvas.drawRoundRect(rect, radius, radius, rimPaint);
        canvas.drawRoundRect(rect, radius, radius, cornerPaint);
        float innerRadius = Math.max(0f, radius - stroke * 1.6f);
        canvas.drawRoundRect(innerRect, innerRadius, innerRadius, innerPaint);
    }

    @Override
    public boolean setVisible(boolean visible, boolean restart) {
        boolean changed = super.setVisible(visible, restart);
        if (visible) {
            startAnimation();
        } else {
            stopAnimation();
        }
        return changed;
    }

    private void startAnimation() {
        if (glass == null || animator != null) {
            return;
        }
        animator = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2.0));
        animator.setDuration(9000L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            long now = SystemClock.uptimeMillis();
            // 30fps 足够看出缓慢流动，避免悬浮窗每秒 60 次重绘。
            if (now - lastFrameMs < 33L) {
                return;
            }
            lastFrameMs = now;
            time = (float) a.getAnimatedValue();
            invalidateSelf();
        });
        animator.start();
    }

    private void stopAnimation() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = Math.max(0, Math.min(255, alpha));
        updateShaderUniforms();
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fillPaint.setColorFilter(colorFilter);
        glowPaint.setColorFilter(colorFilter);
        sheenPaint.setColorFilter(colorFilter);
        bevelPaint.setColorFilter(colorFilter);
        rimPaint.setColorFilter(colorFilter);
        cornerPaint.setColorFilter(colorFilter);
        innerPaint.setColorFilter(colorFilter);
        shaderPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    /** 把 API 33 才存在的 RuntimeShader 隔离在独立类里，避免旧系统加载本类时解析不到。 */
    private interface GlassShader {
        Shader shader();

        void set(String name, float... values);
    }

    private static final class Api33Glass implements GlassShader {
        private final RuntimeShader shader;

        Api33Glass() {
            shader = new RuntimeShader(LENS_AGSL);
        }

        @Override
        public Shader shader() {
            return shader;
        }

        @Override
        public void set(String name, float... values) {
            shader.setFloatUniform(name, values);
        }
    }
}
