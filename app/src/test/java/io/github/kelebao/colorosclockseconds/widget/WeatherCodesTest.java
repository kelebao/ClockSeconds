package io.github.kelebao.colorosclockseconds.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

/**
 * vc481：WMO 天气码映射的纯函数单测（不依赖 Android 运行时）。
 *
 * <p>重点是 85/86（阵雪）的回归护栏：修复前 iconKind 会把它归为「太阳」、
 * label 会返回「未知」，两个口径都漏了这一档。</p>
 */
public class WeatherCodesTest {

    @Test
    public void iconKind_clearAndCloudy() {
        assertEquals(WeatherCodes.ICON_SUN, WeatherCodes.iconKind(0));
        // code 1 少云有独立形态：太阳+小云，不再是纯太阳
        assertEquals(WeatherCodes.ICON_PARTLY_CLOUD, WeatherCodes.iconKind(1));
        assertEquals(WeatherCodes.ICON_CLOUD, WeatherCodes.iconKind(2));
        assertEquals(WeatherCodes.ICON_CLOUD, WeatherCodes.iconKind(3));
        assertEquals(WeatherCodes.ICON_CLOUD, WeatherCodes.iconKind(45));
        assertEquals(WeatherCodes.ICON_CLOUD, WeatherCodes.iconKind(48));
    }

    @Test
    public void iconKind_partlyCloud_isSeparateFromSun() {
        assertEquals(WeatherCodes.ICON_PARTLY_CLOUD, WeatherCodes.iconKind(1));
        assertNotEquals(WeatherCodes.ICON_SUN, WeatherCodes.iconKind(1));
        assertNotEquals(WeatherCodes.ICON_CLOUD, WeatherCodes.iconKind(1));
    }

    @Test
    public void iconKind_rain() {
        assertEquals(WeatherCodes.ICON_RAIN, WeatherCodes.iconKind(51));
        assertEquals(WeatherCodes.ICON_RAIN, WeatherCodes.iconKind(57));
        assertEquals(WeatherCodes.ICON_RAIN, WeatherCodes.iconKind(61));
        assertEquals(WeatherCodes.ICON_RAIN, WeatherCodes.iconKind(67));
        assertEquals(WeatherCodes.ICON_RAIN, WeatherCodes.iconKind(80));
        assertEquals(WeatherCodes.ICON_RAIN, WeatherCodes.iconKind(82));
    }

    @Test
    public void iconKind_snow_includesSnowShowers() {
        assertEquals(WeatherCodes.ICON_SNOW, WeatherCodes.iconKind(71));
        assertEquals(WeatherCodes.ICON_SNOW, WeatherCodes.iconKind(75));
        assertEquals(WeatherCodes.ICON_SNOW, WeatherCodes.iconKind(77));
        // 回归护栏：85/86 阵雪曾落到 cloud=false 分支被画成太阳。
        assertEquals(WeatherCodes.ICON_SNOW, WeatherCodes.iconKind(85));
        assertEquals(WeatherCodes.ICON_SNOW, WeatherCodes.iconKind(86));
    }

    @Test
    public void iconKind_storm() {
        assertEquals(WeatherCodes.ICON_STORM, WeatherCodes.iconKind(95));
        assertEquals(WeatherCodes.ICON_STORM, WeatherCodes.iconKind(96));
        assertEquals(WeatherCodes.ICON_STORM, WeatherCodes.iconKind(99));
    }

    @Test
    public void label_snowShowers() {
        assertEquals("阵雪", WeatherCodes.label(85));
        assertEquals("阵雪", WeatherCodes.label(86));
    }

    @Test
    public void iconAndLabel_agreeOnEveryKnownCode() {
        // 凡有明确天气含义的代码，都不该出现「被画成太阳但文字不是晴」或文字=未知。
        int[] codes = {0, 1, 2, 3, 45, 48, 51, 55, 61, 66, 71, 75, 77, 80, 82, 85, 86, 95, 99};
        for (int code : codes) {
            assertNotEquals("code " + code + " 不应该是未知",
                    "未知", WeatherCodes.label(code));
            if (code != 0 && code != 1) {
                assertNotEquals("code " + code + " 不应被画成太阳",
                        WeatherCodes.ICON_SUN, WeatherCodes.iconKind(code));
            }
        }
    }
}
