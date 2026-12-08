package io.github.kelebao.colorosclockseconds.hook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * vc594 guards: 电池电量数字必须从渐变遮罩里摘出来。
 *
 * <p>样本全部取真机 2026-12-05 实测值：本体 {@code #45FFFFFF}（alpha 69 白）、描边
 * {@code #99FFFFFF}（alpha 153 白）、电量数字 {@code #FFFFFFFF}（alpha 255 白）、
 * 电量填充 {@code #24B232}（绿）。本体与数字同为白色，只能靠 alpha 区分。</p>
 */
public class StatusIconBatteryGlyphTest {

    private static final int W = 15;
    private static final int H = 11;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int BODY_WHITE = 0x45FFFFFF;
    private static final int STROKE_WHITE = 0x99FFFFFF;
    private static final int GREEN_FILL = 0xFF24B232;
    private static final int DARK_EMPTY = 0xFF2E2825;
    private static final int GLYPH_COL_A = 5;
    private static final int GLYPH_COL_B = 9;
    private static final int GLYPH_ROW_FROM = 3;
    private static final int GLYPH_ROW_TO = 7;

    /** 假图标：1px 描边 + 左侧 fillColor 填充 + 右侧 bodyColor 空槽 + 中间白字。 */
    private static int[] icon(int fillColor, int bodyColor) {
        int[] pix = new int[W * H];
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                boolean border = x == 0 || y == 0 || x == W - 1 || y == H - 1;
                boolean filled = x <= 7;
                pix[y * W + x] = border ? STROKE_WHITE : (filled ? fillColor : bodyColor);
            }
        }
        for (int y = GLYPH_ROW_FROM; y <= GLYPH_ROW_TO; y++) {
            pix[y * W + GLYPH_COL_A] = WHITE;
            pix[y * W + GLYPH_COL_B] = WHITE;
        }
        return pix;
    }

    private static int glyphCount() {
        return (GLYPH_ROW_TO - GLYPH_ROW_FROM + 1) * 2;
    }

    @Test
    public void splitsWhiteDigitsAtLowBattery() {
        // 低电量：本体是 69/255 白的空槽 + 一小段绿色填充，数字是 255 白
        int[] pix = icon(GREEN_FILL, BODY_WHITE);
        int[] glyphs = new int[pix.length];
        int n = StatusIconBatteryGlyph.split(pix, W, H, glyphs);
        assertEquals(glyphCount(), n);
        assertEquals(WHITE, glyphs[GLYPH_ROW_FROM * W + GLYPH_COL_A]);
        assertEquals(0, pix[GLYPH_ROW_FROM * W + GLYPH_COL_A] >>> 24);
        assertEquals(GREEN_FILL, pix[GLYPH_ROW_FROM * W + GLYPH_COL_A + 1]);
    }

    @Test
    public void splitsWhiteDigitsOnBrightFill() {
        int[] pix = icon(GREEN_FILL, GREEN_FILL);
        int[] glyphs = new int[pix.length];
        assertEquals(glyphCount(), StatusIconBatteryGlyph.split(pix, W, H, glyphs));
        assertEquals(WHITE, glyphs[GLYPH_ROW_FROM * W + GLYPH_COL_B]);
    }

    @Test
    public void keepsTranslucentBodyAndStrokeAndFillInMask() {
        int[] pix = icon(GREEN_FILL, BODY_WHITE);
        int[] glyphs = new int[pix.length];
        StatusIconBatteryGlyph.split(pix, W, H, glyphs);
        int bodyIndex = GLYPH_ROW_FROM * W + 11;
        assertEquals(BODY_WHITE, pix[bodyIndex]);
        assertEquals(0, glyphs[bodyIndex]);
        assertEquals(STROKE_WHITE, pix[0]);
        assertEquals(GREEN_FILL, pix[GLYPH_ROW_FROM * W + 1]);
    }

    @Test
    public void keepsSaturatedFillEvenWhenOpaque() {
        // 绿色填充 alpha 是 255，但不是中性白，不能被当成字形
        int[] pix = new int[W * H];
        for (int i = 0; i < pix.length; i++) pix[i] = GREEN_FILL;
        pix[5 * W + 5] = WHITE;
        int[] glyphs = new int[pix.length];
        assertEquals(1, StatusIconBatteryGlyph.split(pix, W, H, glyphs));
        assertEquals(WHITE, glyphs[5 * W + 5]);
    }

    @Test
    public void edgeInsetRejectsBorderWhite() {
        int[] pix = new int[W * H];
        for (int i = 0; i < pix.length; i++) pix[i] = BODY_WHITE;
        int center = (H / 2) * W + (W / 2);
        pix[0] = WHITE;
        pix[center] = WHITE;
        pix[(H / 2) * W + W - 1] = WHITE;
        int[] glyphs = new int[pix.length];
        assertEquals(1, StatusIconBatteryGlyph.split(pix, W, H, glyphs));
        assertEquals(WHITE, glyphs[center]);
        assertEquals(WHITE, pix[0]);
        assertEquals(WHITE, pix[(H / 2) * W + W - 1]);
    }

    @Test
    public void fullyOpaqueIconIsNotSplit() {
        // 整颗都不透明：分不出本体和字形，按常规整块上色，不能摘出一层把图标变白
        int w = 30, h = 20;
        int[] pix = new int[w * h];
        for (int i = 0; i < pix.length; i++) pix[i] = WHITE;
        int[] before = pix.clone();
        int[] glyphs = new int[pix.length];
        assertEquals(0, StatusIconBatteryGlyph.split(pix, w, h, glyphs));
        for (int i = 0; i < pix.length; i++) {
            assertEquals(before[i], pix[i]);
            assertEquals(0, glyphs[i]);
        }
    }

    @Test
    public void transparentIconIsNotSplit() {
        int[] pix = new int[W * H];
        int[] glyphs = new int[W * H];
        assertEquals(0, StatusIconBatteryGlyph.split(pix, W, H, glyphs));
    }

    @Test
    public void candidateRuleMatchesMeasuredColors() {
        int x = 5, y = 5;
        assertTrue(StatusIconBatteryGlyph.isGlyphCandidate(WHITE, x, y, W, H));
        assertFalse(StatusIconBatteryGlyph.isGlyphCandidate(BODY_WHITE, x, y, W, H));
        assertFalse(StatusIconBatteryGlyph.isGlyphCandidate(STROKE_WHITE, x, y, W, H));
        assertFalse(StatusIconBatteryGlyph.isGlyphCandidate(GREEN_FILL, x, y, W, H));
        assertFalse(StatusIconBatteryGlyph.isGlyphCandidate(DARK_EMPTY, x, y, W, H));
        assertTrue(StatusIconBatteryGlyph.luma(WHITE) >= StatusIconBatteryGlyph.GLYPH_MIN_LUMA);
        assertTrue(StatusIconBatteryGlyph.luma(GREEN_FILL) < StatusIconBatteryGlyph.GLYPH_MIN_LUMA);
    }

    @Test
    public void bodyAlphaKeepsFillLevelContrast() {
        // 真机实测 alpha：空槽 69、描边 122、电量填充 220、数字 255
        assertEquals(0, StatusIconBatteryGlyph.bodyAlpha(0));
        assertEquals(85, StatusIconBatteryGlyph.bodyAlpha(34));
        assertEquals(120, StatusIconBatteryGlyph.bodyAlpha(69));
        assertEquals(255, StatusIconBatteryGlyph.bodyAlpha(122));
        assertEquals(255, StatusIconBatteryGlyph.bodyAlpha(220));
        assertEquals(255, StatusIconBatteryGlyph.bodyAlpha(255));
        // 填充段必须明显亮于空槽，开色后才看得出电量条长短
        assertTrue(StatusIconBatteryGlyph.bodyAlpha(220)
                >= 2.0f * StatusIconBatteryGlyph.bodyAlpha(69));
        int prev = -1;
        for (int a = 0; a <= 255; a++) {
            int cur = StatusIconBatteryGlyph.bodyAlpha(a);
            assertTrue("monotonic at " + a, cur >= prev);
            prev = cur;
        }
    }

    @Test
    public void whiteFillStaysInGradientMask() {
        int w = 91, h = 56;
        int[] pix = new int[w * h];
        for (int y = 20; y < 40; y++) {
            for (int x = 15; x < 50; x++) {
                pix[y * w + x] = 0xDCFFFFFF;
            }
            // 深色数字把白色填充切成几段，模拟真机未充电状态。
            for (int x = 26; x < 32; x++) pix[y * w + x] = 0xFF101010;
            for (int x = 38; x < 44; x++) pix[y * w + x] = 0xFF101010;
        }
        for (int y = 4; y < 18; y++) {
            for (int x = 60; x < 63; x++) {
                pix[y * w + x] = 0xFFFFFFFF;
            }
            for (int x = 72; x < 75; x++) {
                pix[y * w + x] = 0xFFFFFFFF;
            }
        }
        int[] glyph = new int[w * h];
        int n = StatusIconBatteryGlyph.split(pix, w, h, glyph);
        assertTrue("digits should be split", n > 0);
        assertEquals("white fill must keep alpha for gradient",
                0xDC, (pix[25 * w + 20] >>> 24) & 0xff);
        assertEquals("white fill must not be drawn as glyph", 0, glyph[25 * w + 20]);
        assertEquals("digit pixel must leave the mask", 0, (pix[8 * w + 61] >>> 24) & 0xff);
        assertTrue("digit pixel must go to glyph layer", glyph[8 * w + 61] != 0);
    }

    @Test
    public void whiteDigitHolesStayInGradientMask() {
        int w = 91, h = 56;
        int[] pix = new int[w * h];
        for (int y = 16; y < 44; y++) {
            for (int x = 10; x < 80; x++) pix[y * w + x] = 0xDC24B232;
        }
        for (int y = 20; y < 40; y++) {
            for (int x = 48; x < 58; x++) pix[y * w + x] = 0xFFFFFFFF;
            for (int x = 62; x < 72; x++) pix[y * w + x] = 0xFFFFFFFF;
            pix[y * w + 47] = 0xFF101010;
            pix[y * w + 58] = 0xFF101010;
            pix[y * w + 61] = 0xFF101010;
            pix[y * w + 72] = 0xFF101010;
        }
        for (int x = 47; x <= 72; x++) {
            pix[19 * w + x] = 0xFF101010;
            pix[40 * w + x] = 0xFF101010;
        }
        int[] glyph = new int[w * h];
        int n = StatusIconBatteryGlyph.split(pix, w, h, glyph);
        assertEquals(0, n);
        assertEquals(0xFF, (pix[30 * w + 52] >>> 24) & 0xff);
        assertEquals(0, glyph[30 * w + 52]);
    }

    @Test
    public void separatedWhiteDigitsSurviveRowCheck() {
        int w = 91, h = 56;
        int[] pix = new int[w * h];
        for (int y = 16; y < 44; y++) {
            for (int x = 10; x < 80; x++) pix[y * w + x] = 0xDC24B232;
        }
        for (int y = 20; y < 40; y++) {
            for (int x = 25; x < 28; x++) pix[y * w + x] = 0xFFFFFFFF;
            for (int x = 42; x < 45; x++) pix[y * w + x] = 0xFFFFFFFF;
            for (int x = 60; x < 63; x++) pix[y * w + x] = 0xFFFFFFFF;
        }
        int[] glyph = new int[w * h];
        int n = StatusIconBatteryGlyph.split(pix, w, h, glyph);
        assertTrue("thin digits must survive", n > 0);
        assertTrue("digit pixel goes to glyph layer", glyph[30 * w + 26] != 0);
    }

    @Test
    public void chargingWhiteDigitsAreExtracted() {
        int w = 91, h = 56;
        int[] pix = new int[w * h];
        for (int y = 16; y < 44; y++) {
            for (int x = 10; x < 80; x++) pix[y * w + x] = 0xDC24B232;
        }
        for (int y = 20; y < 40; y++) {
            for (int x = 25; x < 33; x++) pix[y * w + x] = 0xFFFFFFFF;
            for (int x = 42; x < 50; x++) pix[y * w + x] = 0xFFFFFFFF;
            for (int x = 60; x < 68; x++) pix[y * w + x] = 0xFFFFFFFF;
        }
        int[] glyph = new int[w * h];
        int n = StatusIconBatteryGlyph.extractWhite(pix, w, h, glyph);
        assertTrue(n > 0);
        assertTrue(glyph[30 * w + 27] != 0);
        assertEquals(0, (pix[30 * w + 27] >>> 24) & 0xff);
    }

    @Test
    public void extractWhiteDigitsKeepsSolidDigitsAndRejectsWideFill() {
        int w = 91, h = 56;
        int[] pix = new int[w * h];
        // 宽白填充：每行 40px，远超 w * 0.25 的行宽阈值，必须还回本体遮罩。
        for (int y = 20; y < 40; y++) {
            for (int x = 10; x < 50; x++) pix[y * w + x] = 0xDCFFFFFF;
        }
        // 实心数字笔画：每行 8px，低于阈值，必须保留为系统白色字形层。
        for (int y = 20; y < 40; y++) {
            for (int x = 58; x < 66; x++) pix[y * w + x] = 0xFFFFFFFF;
            for (int x = 72; x < 80; x++) pix[y * w + x] = 0xFFFFFFFF;
        }
        int[] glyph = new int[w * h];
        int n = StatusIconBatteryGlyph.extractWhiteDigits(pix, w, h, glyph);
        assertEquals(2 * 20 * 8, n);
        assertEquals(0, glyph[30 * w + 20]);
        assertEquals(0xDC, (pix[30 * w + 20] >>> 24) & 0xff);
        assertEquals(0xFFFFFFFF, glyph[30 * w + 60]);
        assertEquals(0, (pix[30 * w + 60] >>> 24) & 0xff);
    }

    @Test
    public void extractWhiteDigitsNeverKeepsWholeWhiteFill() {
        int w = 91, h = 56;
        int[] pix = new int[w * h];
        for (int i = 0; i < pix.length; i++) pix[i] = 0xFFFFFFFF;
        int[] glyph = new int[w * h];
        assertEquals(0, StatusIconBatteryGlyph.extractWhiteDigits(pix, w, h, glyph));
        for (int i = 0; i < pix.length; i++) {
            assertEquals(0xFFFFFFFF, pix[i]);
            assertEquals(0, glyph[i]);
        }
    }

    @Test
    public void extractWhiteDigitsRejectsFlatWhiteStripes() {
        int w = 91, h = 56;
        int[] pix = new int[w * h];
        // 未充电 ROM 的扁平白填充横条（实测 17–21px 宽、1–8px 高）。
        for (int y = 20; y < 28; y++) {
            for (int x = 10; x < 31; x++) pix[y * w + x] = 0xDCFFFFFF;
        }
        for (int y = 31; y < 36; y++) {
            for (int x = 10; x < 31; x++) pix[y * w + x] = 0xDCFFFFFF;
        }
        // 高窄数字笔画，必须保留并画回白色。
        for (int y = 20; y < 40; y++) {
            for (int x = 60; x < 70; x++) pix[y * w + x] = 0xFFFFFFFF;
            for (int x = 74; x < 84; x++) pix[y * w + x] = 0xFFFFFFFF;
        }
        int[] glyph = new int[w * h];
        int n = StatusIconBatteryGlyph.extractWhiteDigits(pix, w, h, glyph);
        assertEquals(2 * 20 * 10, n);
        assertEquals(0, glyph[24 * w + 20]);
        assertEquals(0xDC, (pix[24 * w + 20] >>> 24) & 0xff);
        assertEquals(0xFFFFFFFF, glyph[30 * w + 65]);
        assertEquals(0, (pix[30 * w + 65] >>> 24) & 0xff);
    }

    @Test
    public void extractWhiteDigitsRejectsWideFillSplitByDarkDigits() {
        int w = 91, h = 56;
        int[] pix = new int[w * h];
        for (int y = 20; y < 40; y++) {
            for (int x = 10; x < 50; x++) pix[y * w + x] = 0xDCFFFFFF;
            // 深色数字把宽白填充切成两段短 run，旧的最长连续段判据会漏掉。
            for (int x = 29; x < 33; x++) pix[y * w + x] = 0xFF101010;
            // 真实白色数字笔画：每行 8px，应保留。
            for (int x = 60; x < 68; x++) pix[y * w + x] = 0xFFFFFFFF;
        }
        int[] glyph = new int[w * h];
        int n = StatusIconBatteryGlyph.extractWhiteDigits(pix, w, h, glyph);
        assertEquals(20 * 8, n);
        assertEquals(0, glyph[30 * w + 20]);
        assertEquals(0xDC, (pix[30 * w + 20] >>> 24) & 0xff);
        assertEquals(0xFFFFFFFF, glyph[30 * w + 63]);
        assertEquals(0, (pix[30 * w + 63] >>> 24) & 0xff);
    }
}
