package io.github.kelebao.colorosclockseconds.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** vc559: 五个桌面组件共用的等比缩放护栏。 */
public class WidgetScalingTest {
    @Test
    public void uniform_usesSmallerRatio_notSeparateXy() {
        float s = WidgetScaling.uniform(350, 194, 724f, 295f);
        assertEquals(350f / 724f, s, 0.0001f);
        assertTrue("设计高度不得超出槽位", 295f * s <= 194f + 0.0001f);
    }

    @Test
    public void uniform_heightLimited_wideSlot() {
        float s = WidgetScaling.uniform(724, 200, 724f, 295f);
        assertEquals(200f / 295f, s, 0.0001f);
        assertTrue("设计宽度不得超出槽位", 724f * s <= 724f + 0.0001f);
    }

    @Test
    public void centerOffset_andPx_areSymmetric() {
        float s = WidgetScaling.uniform(350, 194, 724f, 295f);
        // 宽度是限制边，水平没有留白。
        assertEquals(0, WidgetScaling.centerOffsetPx(350, 724f, s, 3f));
        int py = WidgetScaling.centerOffsetPx(194, 295f, s, 3f);
        assertTrue(py > 0);
        assertEquals(Math.round(295f * s * 3f), Math.round(194f * 3f) - 2 * py, 2);
        assertEquals(30, WidgetScaling.px(10f, 3f));
    }
}
