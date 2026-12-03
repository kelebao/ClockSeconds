package io.github.kelebao.colorosclockseconds.widget;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** vc571: 五组件共享的槽位纵向放大纯函数护栏。 */
public class WidgetScalingVerticalBoostTest {

    @Test
    public void tallSlot_boosts() {
        assertEquals(1.21f, WidgetScaling.verticalBoost(386, 219, 320, 150), 0.01f);
    }

    @Test
    public void sameRatio_staysOne() {
        assertEquals(1f, WidgetScaling.verticalBoost(320, 150, 320, 150), 0.001f);
        assertEquals(1f, WidgetScaling.verticalBoost(400, 100, 320, 150), 0.001f);
    }

    @Test
    public void extreme_capped() {
        assertEquals(1.6f, WidgetScaling.verticalBoost(200, 300, 320, 150), 0.001f);
    }

    @Test
    public void invalidInputs_safe() {
        assertEquals(1f, WidgetScaling.verticalBoost(0, 0, 320, 150), 0f);
        assertEquals(1f, WidgetScaling.verticalBoost(320, 150, 0, 150), 0f);
    }

    @Test
    public void weatherClockDelegate_matchesShared() {
        assertEquals(WidgetScaling.verticalBoost(386, 219, 320, 150),
                WeatherClockWidgetProvider.verticalBoost(386, 219), 0f);
    }
}
