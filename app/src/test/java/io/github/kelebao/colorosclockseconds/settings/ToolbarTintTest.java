package io.github.kelebao.colorosclockseconds.settings;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ToolbarTintTest {
    @Test public void normalAndPressedMeetContrastTargets() {
        int background = 0xFF20203A;
        int base = 0xFF8FE3D2;
        int[] colors = ToolbarTint.colorsFor(base, background);
        assertTrue(ToolbarTint.contrastRatio(colors[0], background) >= 3.0f);
        assertTrue(ToolbarTint.contrastRatio(colors[1], background) >= 4.5f);
    }

    @Test public void disabledKeepsRgbAndUsesHalfAlpha() {
        int base = 0xFF6C4CF1;
        int background = 0xFF20203A;
        int[] colors = ToolbarTint.colorsFor(base, background);
        assertEquals(0x66, (colors[2] >>> 24) & 0xFF);
        assertEquals(colors[0] & 0x00FFFFFF, colors[2] & 0x00FFFFFF);
    }
}
