package io.github.kelebao.colorosclockseconds.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

/**
 * vc584: 字体单位与时间格式回归护栏。
 *
 * <p>vc583 把五个组件的 TextClock 字号统一改成 sp，导致绿意/秋树这类
 * 「按槽位像素算出的设计字号」被系统 fontScale 二次缩小（NX741J fontScale=0.85）；
 * vc584 拆成 sp（排印字号）与 px（设计像素字号）两条路径。</p>
 *
 * <p>同时锁定秋树小时/分钟必须用独立格式：WidgetTextClock 默认格式是完整
 * HH:mm:ss，会覆盖布局里声明的 HH/mm，导致小时位显示成「20:39:23」并与分钟重叠。</p>
 */
public class WidgetTextClockFormatTest {

    /** 排印字号走 sp，跟随系统字体缩放。 */
    @Test
    public void typographicSize_usesSpUnit() {
        assertEquals(android.util.TypedValue.COMPLEX_UNIT_SP,
                WidgetTextClock.unitOf(WidgetTextClock.Mode.TYPOGRAPHIC));
    }

    /** 设计像素字号走 px，不受系统字体缩放二次影响。 */
    @Test
    public void designPixelSize_usesPxUnit() {
        assertEquals(android.util.TypedValue.COMPLEX_UNIT_PX,
                WidgetTextClock.unitOf(WidgetTextClock.Mode.DESIGN_PX));
    }

    /** sp 与 px 两条路径必须不同，避免 vc583 那种「全改 sp」的回归。 */
    @Test
    public void spAndPx_areDistinct() {
        assertNotEquals(WidgetTextClock.unitOf(WidgetTextClock.Mode.TYPOGRAPHIC),
                WidgetTextClock.unitOf(WidgetTextClock.Mode.DESIGN_PX));
    }

    /** 秋树小时位只用 HH、分钟位只用 mm，不能是完整时间。 */
    @Test
    public void autumnHourAndMinute_usePartialFormats() {
        assertEquals("HH", WidgetTextClock.FORMAT_HOUR_24);
        assertEquals("mm", WidgetTextClock.FORMAT_MINUTE_24);
        assertNotEquals(WidgetTextClock.FORMAT_24, WidgetTextClock.FORMAT_HOUR_24);
        assertNotEquals(WidgetTextClock.FORMAT_24, WidgetTextClock.FORMAT_MINUTE_24);
    }
}
