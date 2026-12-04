package io.github.kelebao.colorosclockseconds.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * vc577: 设备参数采集的纯逻辑护栏。
 *
 * <p>重点锁住「槽位纵横比 vs 设计画布比例」的偏差判定——跨机型排版问题的
 * 判定依据：设计高按实际纵向比例画完后仍与槽位高差得多，就是纵向没铺满。</p>
 */
public class DeviceLayoutReportTest {

    /** 海岸票设计画布 724×295（比例 2.45）。 */
    @Test
    public void coastTallSlot_leavesVerticalSlack() {
        // 槽位 647×425：横向约束更紧，sx=0.894；纵向富余 1.44 倍 → boost 封顶 1.2。
        float sx = WidgetScaling.uniform(647, 425, 724f, 295f);
        float boost = WidgetScaling.verticalBoost(647, 425, 724f, 295f);
        float sy = sx * boost;
        assertEquals(0.894f, sx, 0.002f);
        assertEquals(1.2f, boost, 0.001f);
        // 内容画高 316dp，槽位高 425dp → 纵向留白 108dp，正是截图里的空沙滩。
        float drawn = 295f * sy;
        assertEquals(316f, drawn, 1.5f);
        assertTrue("纵向应留白", 425f - drawn > 100f);
    }

    /** 高瘦槽位：boost 仍封顶 1.2，不得无限放大。 */
    @Test
    public void boostIsCappedAt120() {
        assertEquals(1.2f, WidgetScaling.verticalBoost(600, 900, 724f, 295f), 0.001f);
        assertEquals(1.2f, WidgetScaling.verticalBoost(724, 1000, 724f, 295f), 0.001f);
    }

    /** 扁槽位（宽>设计比例）不放大。 */
    @Test
    public void wideSlotKeepsBoostAtOne() {
        assertEquals(1f, WidgetScaling.verticalBoost(1000, 200, 724f, 295f), 0.001f);
    }

    /** 绿意/秋树设计画布 2560 宽：同槽位下 sx 相同但绘制高度不同。 */
    @Test
    public void limeAndAutumnShareScaleButNotHeight() {
        float sx = WidgetScaling.uniform(774, 425, 2560f, 1080f);
        assertEquals(0.3023f, sx, 0.001f);
        float limeH = 1080f * sx;
        float autumnH = 1340f * sx;
        assertTrue("秋树比绿意高", autumnH > limeH);
        assertEquals(405f, autumnH, 2f);
    }

    /** vc581: 从原始 dump 中只挑槽位相关键（纯字符串，便于单测）。 */
    @Test
    public void filterSlotLines_picksOnlySlotKeys() {
        String dump = "appWidgetMinWidth=349\nappWidgetMinHeight=108\n"
                + "somePrivateKey=xyz\nappWidgetSizes=349.0x108.0\n";
        String out = DeviceLayoutReport.filterSlotLines(dump);
        assertTrue(out.contains("appWidgetMinWidth=349"));
        assertTrue(out.contains("appWidgetMinHeight=108"));
        assertTrue(out.contains("appWidgetSizes=349.0x108.0"));
        assertTrue("非槽位键不应出现", !out.contains("somePrivateKey"));
    }

    /** vc581: 退化输入不崩溃。 */
    @Test
    public void filterSlotLines_handlesEmptyAndNull() {
        assertEquals("", DeviceLayoutReport.filterSlotLines(null));
        assertEquals("", DeviceLayoutReport.filterSlotLines(""));
    }

    /** 缩放后宽度不得超过槽位宽度。 */
    @Test
    public void drawnWidthNeverExceedsSlot() {
        int slot = 647;
        float sx = WidgetScaling.uniform(slot, 425, 724f, 295f);
        assertTrue(724f * sx <= slot + 1f);
    }
}
