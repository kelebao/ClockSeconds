package io.github.kelebao.colorosclockseconds.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** vc560: WidgetTextFit 纯函数行为。 */
public class WidgetTextFitTest {

    @Test
    public void noShrink_whenFits() {
        assertEquals(1f, WidgetTextFit.shrinkFactor(100f, 120f, WidgetTextFit.MIN_FACTOR), 1e-6);
        assertEquals(1f, WidgetTextFit.shrinkFactor(120f, 120f, WidgetTextFit.MIN_FACTOR), 1e-6);
        assertEquals(1f, WidgetTextFit.shrinkFactor(0f, 120f, WidgetTextFit.MIN_FACTOR), 1e-6);
        assertEquals(1f, WidgetTextFit.shrinkFactor(100f, 0f, WidgetTextFit.MIN_FACTOR), 1e-6);
    }

    @Test
    public void shrinksProportionally_whenOverflow() {
        // 0.8 高于下限 → 原比例缩放
        assertEquals(0.8f, WidgetTextFit.shrinkFactor(125f, 100f, WidgetTextFit.MIN_FACTOR), 1e-6);
        // 0.5 低于下限 → 钳制到 MIN_FACTOR
        assertEquals(WidgetTextFit.MIN_FACTOR, WidgetTextFit.shrinkFactor(200f, 100f, WidgetTextFit.MIN_FACTOR), 1e-6);
    }

    @Test
    public void respectsMinFactor() {
        float f = WidgetTextFit.shrinkFactor(400f, 100f, WidgetTextFit.MIN_FACTOR);
        assertEquals(WidgetTextFit.MIN_FACTOR, f, 1e-6);
        assertTrue(f > 0f);
    }

}
