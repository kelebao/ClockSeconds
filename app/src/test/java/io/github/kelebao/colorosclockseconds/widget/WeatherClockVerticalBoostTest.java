package io.github.kelebao.colorosclockseconds.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** vc570: 天气时钟纵向放大系数纯函数护栏——高大槽位文字放大、扁槽位维持原排版。 */
public class WeatherClockVerticalBoostTest {

    @Test
    public void tallSlot_boostsProportionally() {
        // 用户反馈机型类槽位（高宽比 ≈0.567，设计稿 150/320=0.469）→ 文字等比放大 1.21
        assertEquals(1.21f, WeatherClockWidgetProvider.verticalBoost(386, 219), 0.01f);
    }

    @Test
    public void nearDesignRatio_staysOne() {
        // 320x150 与设计稿同比例 → 不放大
        assertEquals(1f, WeatherClockWidgetProvider.verticalBoost(320, 150), 0.001f);
        // 更扁的横条（5x1）→ 仍为 1，不做负向缩小
        assertEquals(1f, WeatherClockWidgetProvider.verticalBoost(400, 100), 0.001f);
    }

    @Test
    public void extremeTallSlot_cappedAtOnePointSix() {
        float b = WeatherClockWidgetProvider.verticalBoost(200, 300);
        assertTrue("boost should cap at 1.6 but was " + b, b <= 1.6f);
        assertEquals(1.6f, b, 0.001f);
    }
}
