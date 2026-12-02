package io.github.kelebao.colorosclockseconds.hook;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** vc556：状态栏后缀右贴间距的纯函数护栏。 */
public class SuffixGapSpanTest {
    @Test
    public void computeGapFillsRemainingSlot() {
        assertEquals(100, SuffixGapSpan.computeGap(240, 120, 16, 4));
    }

    @Test
    public void computeGapNeverNegative() {
        assertEquals(0, SuffixGapSpan.computeGap(240, 230, 20, 4));
    }

    @Test
    public void computeGapClampsToSlot() {
        assertEquals(240, SuffixGapSpan.computeGap(240, -100, -100, -10));
    }

    @Test
    public void computeGapIgnoresInvalidSlot() {
        assertEquals(0, SuffixGapSpan.computeGap(0, 10, 10, 0));
        assertEquals(0, SuffixGapSpan.computeGap(-1, 10, 10, 0));
    }

    @Test
    public void computeGapRoundUp() {
        assertEquals(101, SuffixGapSpan.computeGap(240, 120, 15, 4));
    }
}
