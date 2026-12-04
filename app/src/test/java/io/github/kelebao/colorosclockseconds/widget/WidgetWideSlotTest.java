package io.github.kelebao.colorosclockseconds.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * vc578: 扁格子判定护栏，阈值与触发范围全部来自 vc577 检测包实测数据。
 *
 * <p>NX741J（努比亚，349×108dp，槽位比例 3.23）与 PHK110（346×165dp，比例 2.10）
 * 的 deviceLayout 实测值直接锁进单测，防止阈值漂移。</p>
 */
public class WidgetWideSlotTest {

    private static final float LIME_DESIGN_W = 2560f;
    private static final float LIME_DESIGN_H = 1080f;
    private static final float AUTUMN_DESIGN_W = 2560f;
    private static final float AUTUMN_DESIGN_H = 1340f;
    private static final float WEATHER_DESIGN_W = 320f;
    private static final float WEATHER_DESIGN_H = 150f;
    private static final float COAST_DESIGN_W = 724f;
    private static final float COAST_DESIGN_H = 295f;
    private static final float DESKTOP_DESIGN_W = 250f;
    private static final float DESKTOP_DESIGN_H = 90f;

    /** NX741J 349×108：绿意(1.363)/天气(1.52)/秋树(1.69) 必须触发重排。 */
    @Test
    public void nubiaWideSlots_trigger() {
        assertTrue(WidgetWideSlot.isWideSlot(349, 108, LIME_DESIGN_W, LIME_DESIGN_H));
        assertTrue(WidgetWideSlot.isWideSlot(349, 108, WEATHER_DESIGN_W, WEATHER_DESIGN_H));
        assertTrue(WidgetWideSlot.isWideSlot(349, 108, AUTUMN_DESIGN_W, AUTUMN_DESIGN_H));
    }

    /** NX741J 349×108：海岸票(1.317)/桌面数字(1.217) 不触发，保持原布局。 */
    @Test
    public void nubiaCoastAndDesktop_stayPut() {
        assertFalse(WidgetWideSlot.isWideSlot(349, 108, COAST_DESIGN_W, COAST_DESIGN_H));
        assertFalse(WidgetWideSlot.isWideSlot(349, 108, DESKTOP_DESIGN_W, DESKTOP_DESIGN_H));
    }

    /** PHK110 346×165：全部五个组件都不触发（正常槽位零变化的前提）。 */
    @Test
    public void phk110NormalSlots_neverTrigger() {
        assertFalse(WidgetWideSlot.isWideSlot(346, 165, LIME_DESIGN_W, LIME_DESIGN_H));
        assertFalse(WidgetWideSlot.isWideSlot(346, 165, WEATHER_DESIGN_W, WEATHER_DESIGN_H));
        assertFalse(WidgetWideSlot.isWideSlot(346, 165, AUTUMN_DESIGN_W, AUTUMN_DESIGN_H));
        assertFalse(WidgetWideSlot.isWideSlot(346, 165, COAST_DESIGN_W, COAST_DESIGN_H));
        assertFalse(WidgetWideSlot.isWideSlot(346, 165, DESKTOP_DESIGN_W, DESKTOP_DESIGN_H));
    }

    /** 阈值 1.34 必须落在海岸票 1.317 与绿意 1.363 的实测窗口中间。 */
    @Test
    public void threshold_sitsInsideMeasuredWindow() {
        float coastFactor = WidgetWideSlot.wideFactor(349, 108, COAST_DESIGN_W, COAST_DESIGN_H);
        float limeFactor = WidgetWideSlot.wideFactor(349, 108, LIME_DESIGN_W, LIME_DESIGN_H);
        assertTrue(coastFactor > 1.30f && coastFactor < WidgetWideSlot.THRESHOLD);
        assertTrue(limeFactor > WidgetWideSlot.THRESHOLD && limeFactor < 1.40f);
    }

    /** 非法/退化输入不崩溃、不误触发。 */
    @Test
    public void degenerateInputs_returnSafely() {
        assertFalse(WidgetWideSlot.isWideSlot(0, 108, LIME_DESIGN_W, LIME_DESIGN_H));
        assertFalse(WidgetWideSlot.isWideSlot(349, 0, LIME_DESIGN_W, LIME_DESIGN_H));
        assertFalse(WidgetWideSlot.isWideSlot(349, 108, 0f, 1080f));
        assertTrue(WidgetWideSlot.isWideSlot(720, 108, LIME_DESIGN_W, LIME_DESIGN_H));
    }

    /** 上限 651×201（NX741J 拉大后）：仍按比例判定，绿意/天气/秋树触发。 */
    @Test
    public void nubiaMaxSlot_stillTriggersForStretchyWidgets() {
        assertTrue(WidgetWideSlot.isWideSlot(651, 201, LIME_DESIGN_W, LIME_DESIGN_H));
        assertTrue(WidgetWideSlot.isWideSlot(651, 201, WEATHER_DESIGN_W, WEATHER_DESIGN_H));
        assertFalse(WidgetWideSlot.isWideSlot(651, 201, COAST_DESIGN_W, COAST_DESIGN_H));
    }

    /** 像素与 dp 判定一致（比值无量纲）：349×108dp@3.25 ≈ 1134×351px。 */
    @Test
    public void pixelAndDpAgree() {
        float dpFactor = WidgetWideSlot.wideFactor(349, 108, LIME_DESIGN_W, LIME_DESIGN_H);
        float pxFactor = WidgetWideSlot.wideFactor(349 * 3.25f, 108 * 3.25f, LIME_DESIGN_W, LIME_DESIGN_H);
        assertEquals(dpFactor, pxFactor, 0.001f);
    }

    /** 字号系数：阈值内恒 1；1.52 处约 1.29；封顶 1.3。 */
    @Test
    public void spreadTextFactor_rampAndCap() {
        assertEquals(1f, WidgetWideSlot.spreadTextFactor(1.0f), 0.001f);
        assertEquals(1f, WidgetWideSlot.spreadTextFactor(WidgetWideSlot.THRESHOLD), 0.001f);
        float atNubia = WidgetWideSlot.spreadTextFactor(1.52f);
        assertTrue("NX741J 处应接近 1.3: " + atNubia, atNubia > 1.25f && atNubia <= 1.3f);
        assertEquals(1.3f, WidgetWideSlot.spreadTextFactor(2.5f), 0.001f);
    }

    /**
     * vc580: PHK110 上报 346×165（比例 2.10 ≤ 2.5）五个组件高度全部不变。
     */
    @Test
    public void phk110Height_correctionNeverTouches() {
        assertEquals(165, WidgetScaling.correctedHeight(346, 165));
        assertEquals(110, WidgetScaling.correctedHeight(240, 110));
        assertEquals(165, WidgetScaling.correctedHeight(346, 165)); // 桌面真实槽位
        assertEquals(Math.round(651f / 1.9f), WidgetScaling.correctedHeight(651, 201)); // 上限宽格同样按目标比例补高
    }

    /** vc580: NX741J 349×108（比例 3.23）按目标 1.9 反推到 184dp。 */
    @Test
    public void nubiaHeight_correctedToRealAspect() {
        assertEquals(184, WidgetScaling.correctedHeight(349, 108));
        assertEquals(184, WidgetScaling.correctedHeight(349, 110));
        assertEquals(Math.round(651f / 1.9f), WidgetScaling.correctedHeight(651, 201));
    }

    /** vc580: 校正只增不减；非法输入安全回退。 */
    @Test
    public void heightCorrection_neverShrinksAndHandlesDegenerate() {
        assertEquals(108, WidgetScaling.correctedHeight(0, 108));
        assertEquals(0, WidgetScaling.correctedHeight(349, 0));
        assertEquals(200, WidgetScaling.correctedHeight(349, 200));
        assertTrue(WidgetScaling.correctedHeight(1000, 100) > 100);
    }

    /** vc582: TextClock 时间格式锁定 24/12 小时口径。 */
    @Test
    public void launcherClock_formatsStable() {
        assertEquals("HH:mm:ss", WidgetTextClock.FORMAT_24);
        assertEquals("h:mm:ss a", WidgetTextClock.FORMAT_12);
    }

    /** vc583: px→sp 换算，density=1 时恒等；非法密度回退 1x。 */
    @Test
    public void pxToSp_isIdentityAtDensityOne() {
        assertEquals(32f, WidgetTextClock.pxToSp(32f, 1f), 0.001f);
        assertEquals(104f, WidgetTextClock.pxToSp(104f, 1f), 0.001f);
        assertEquals(32f, WidgetTextClock.pxToSp(32f, 0f), 0.001f);
        assertEquals(32f, WidgetTextClock.pxToSp(32f, -1f), 0.001f);
        assertEquals(32f, WidgetTextClock.pxToSp(32f, Float.NaN), 0.001f);
    }

    /** vc583: NX741J 实测 density=3.25；换算后交给系统按 fontScale=0.85 缩放。 */
    @Test
    public void pxToSp_dividesByRealDensity() {
        assertEquals(104f / 3.25f, WidgetTextClock.pxToSp(104f, 3.25f), 0.001f);
        assertEquals(26f, WidgetTextClock.pxToSp(26f * 3.25f, 3.25f), 0.001f);
    }

    /** vc579 左内衬：8dp × 密度；异常密度回退 1x；永不为负。 */
    @Test
    public void leftInsetPx_scalesWithDensityAndNeverNegative() {
        assertEquals(26, WidgetWideSlot.leftInsetPx(3.25f));
        assertEquals(8, WidgetWideSlot.leftInsetPx(1f));
        assertEquals(8, WidgetWideSlot.leftInsetPx(0f));
        assertEquals(8, WidgetWideSlot.leftInsetPx(Float.NaN));
        assertTrue(WidgetWideSlot.leftInsetPx(-2f) >= 0);
    }
}
