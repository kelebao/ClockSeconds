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
import android.os.Build;

/**
 * 悬浮时间窗底座：借鉴 Bili Liquid Glass 的光学层（Apache-2.0，原项目
 * Tomorisuki2333/BiliLiquidGlass，核心几何参考 Kyant0/AndroidLiquidGlass）。
 *
 * <p>移植到独立悬浮窗的可用部分：
 * <ol>
 *   <li>低浓度玻璃基底染色（窗口本身已用 setBlurBehindRadius 做真实背景模糊）；</li>
 *   <li>竖向弯月玻璃 sheen（顶亮、中段透明、底部微亮）；</li>
 *   <li>裁切在圆角内的内侧暗边，制造玻璃厚度；</li>
 *   <li>API 33+ 用 AGSL SDF 圆角法线计算 45° 菲涅尔高光；低版本用对角渐变回退。</li>
 * </ol>
 * 与 Bili 原模块不同：悬浮窗是独立 Window，Drawable 拿不到宿主内容纹理，
 * 因此不做同源 RenderNode 折射/色散；真实背景模糊由窗口级 blurBehind 提供。</p>
 */
final class FloatRimDrawable extends Drawable {

    /** 玻璃基底染色：vc387 微调到 0x52（约 32%），比 Bili 默认 0.27 稍厚，减少“空玻璃”。 */
    private static final int TINT_ALPHA = 0x52;
    /** 竖向玻璃 sheen（Bili 深色模式参数）。 */
    private static final int SHEEN_TOP = 0x24FFFFFF;
    private static final int SHEEN_MID = 0x00FFFFFF;
    private static final int SHEEN_BOTTOM = 0x14FFFFFF;
    /** 内侧厚度暗边（Bili drawInnerRimDepth）。 */
    private static final int INNER_SHADOW = 0x22000000;
    /** 45° 菲涅尔高光亮度；Bili highlightIntensity 0.50 × dark 系数。 */
    private static final int HIGHLIGHT_ALPHA = 0x66;
    private static final float HIGHLIGHT_ANGLE_DEG = 45f;
    private static final float HIGHLIGHT_FALLOFF = 1.35f;

    /** SDF 圆角矩形 + 法线 + 45° 菲涅尔高光，移植自 LiquidGlassShaders.DEFAULT_HIGHLIGHT_SHADER。 */
    private static final String HIGHLIGHT_AGSL =
            "uniform float2 size;\n" +
            "uniform float4 cornerRadii;\n" +
            "layout(color) uniform half4 color;\n" +
            "uniform float angle;\n" +
            "uniform float falloff;\n" +
            "\n" +
            "float radiusAt(float2 c, float4 radii) {\n" +
            "    if (c.x >= 0.0) {\n" +
            "        if (c.y <= 0.0) return radii.y;\n" +
            "        else return radii.z;\n" +
            "    } else {\n" +
            "        if (c.y <= 0.0) return radii.x;\n" +
            "        else return radii.w;\n" +
            "    }\n" +
            "}\n" +
            "\n" +
            "float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {\n" +
            "    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n" +
            "    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {\n" +
            "        float2 clamped = max(cornerCoord, float2(0.0));\n" +
            "        float len = length(clamped);\n" +
            "        return len > 0.0001 ? sign(coord) * (clamped / len) : float2(0.0);\n" +
            "    } else {\n" +
            "        float gx = step(cornerCoord.y, cornerCoord.x);\n" +
            "        return sign(coord) * float2(gx, 1.0 - gx);\n" +
            "    }\n" +
            "}\n" +
            "\n" +
            "half4 main(float2 coord) {\n" +
            "    float2 halfSize = size * 0.5;\n" +
            "    float2 centered = coord - halfSize;\n" +
            "    float radius = radiusAt(centered, cornerRadii);\n" +
            "    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));\n" +
            "    float2 grad = gradSdRoundedRect(centered, halfSize, gradRadius);\n" +
            "    float2 normal = float2(cos(angle), sin(angle));\n" +
            "    float d = dot(grad, normal);\n" +
            "    float intensity = pow(abs(d), falloff);\n" +
            "    float outAlpha = color.a * intensity;\n" +
            "    return half4(color.rgb * outAlpha, outAlpha);\n" +
            "}\n";

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF localRect = new RectF();
    private final Path clipPath = new Path();
    private final float radius;
    private final float stroke;
    private final int tintRgb;
    private int alpha = 255;
    private GlassShader glass;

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
        rimPaint.setStrokeWidth(Math.max(1.6f, stroke * 1.15f) * 2f);
        rimPaint.setDither(true);
        rimPaint.setMaskFilter(new BlurMaskFilter(Math.max(0.3f, stroke * 0.12f),
                BlurMaskFilter.Blur.NORMAL));
        highlightPaint.setStyle(Paint.Style.STROKE);
        highlightPaint.setStrokeWidth(Math.max(1.6f, stroke * 1.15f) * 2f);
        highlightPaint.setDither(true);
        highlightPaint.setMaskFilter(new BlurMaskFilter(Math.max(0.3f, stroke * 0.12f),
                BlurMaskFilter.Blur.NORMAL));

        if (Build.VERSION.SDK_INT >= 33) {
            try {
                glass = new Api33Glass();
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
        localRect.set(0f, 0f, rect.width(), rect.height());
        clipPath.reset();
        if (!rect.isEmpty()) {
            clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
        }
        sheenPaint.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                new int[]{SHEEN_TOP, SHEEN_MID, SHEEN_BOTTOM},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        // API <33 回退：Bili 的对角双端亮边 + 中段弱光。
        rimPaint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                new int[]{0x66FFFFFF, 0x24FFFFFF, 0x66FFFFFF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        updateShaderUniforms();
    }

    private void updateShaderUniforms() {
        if (glass == null) {
            return;
        }
        glass.setFloat("size", Math.max(1f, localRect.width()), Math.max(1f, localRect.height()));
        glass.setFloat("cornerRadii", radius, radius, radius, radius);
        glass.setColor("color", Color.WHITE);
        glass.setFloat("angle", (float) Math.toRadians(HIGHLIGHT_ANGLE_DEG));
        glass.setFloat("falloff", HIGHLIGHT_FALLOFF);
    }

    @Override
    public void draw(Canvas canvas) {
        if (rect.isEmpty()) {
            return;
        }
        float scale = alpha / 255f;

        // 1) 低浓度玻璃基底：真正的背景模糊来自窗口级 blurBehind。
        fillPaint.setColor((TINT_ALPHA << 24) | tintRgb);
        fillPaint.setAlpha(Math.round(Color.alpha((TINT_ALPHA << 24) | tintRgb) * scale));
        canvas.drawRoundRect(rect, radius, radius, fillPaint);

        // 2) 弯月玻璃 sheen：顶亮、中段透明、底部微亮。
        canvas.drawRoundRect(rect, radius, radius, sheenPaint);

        // 3) 圆角内的厚度暗边。
        canvas.save();
        canvas.clipPath(clipPath);
        innerShadowPaint.setColor(INNER_SHADOW);
        innerShadowPaint.setAlpha(Math.round(Color.alpha(INNER_SHADOW) * scale));
        canvas.drawRoundRect(rect, radius, radius, innerShadowPaint);
        canvas.restore();

        // 4) 45° 菲涅尔高光：API33+ 走 AGSL SDF 法线，低版本走对角渐变。
        canvas.save();
        canvas.clipPath(clipPath);
        if (glass != null) {
            canvas.translate(rect.left, rect.top);
            highlightPaint.setShader(glass.shader());
            highlightPaint.setAlpha(Math.round(HIGHLIGHT_ALPHA * scale));
            canvas.drawRoundRect(localRect, radius, radius, highlightPaint);
            highlightPaint.setShader(null);
        } else {
            rimPaint.setAlpha(Math.round(HIGHLIGHT_ALPHA * scale));
            canvas.drawRoundRect(rect, radius, radius, rimPaint);
        }
        canvas.restore();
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
        highlightPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    /** 把 API 33 才有的 RuntimeShader 隔离在独立类里，旧系统不会解析到它。 */
    private interface GlassShader {
        Shader shader();

        void setFloat(String name, float... values);

        void setColor(String name, int argb);
    }

    private static final class Api33Glass implements GlassShader {
        private final android.graphics.RuntimeShader shader;

        Api33Glass() {
            shader = new android.graphics.RuntimeShader(HIGHLIGHT_AGSL);
        }

        @Override
        public Shader shader() {
            return shader;
        }

        @Override
        public void setFloat(String name, float... values) {
            shader.setFloatUniform(name, values);
        }

        @Override
        public void setColor(String name, int argb) {
            shader.setColorUniform(name, argb);
        }
    }
}
