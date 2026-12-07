package io.github.kelebao.colorosclockseconds.hook;

/**
 * vc594: 状态栏电池图标里「电量数字」像素的分离。
 *
 * <p>真机实测（PHK110 / ColorOS16，2026-12-05）：{@code battery_icon_view} 的离屏位图里
 * <b>本体和电量数字都是白色</b>，只靠 alpha 区分——本体 {@code #45FFFFFF}（69/255）、外框描边
 * 约 153、电量数字 {@code #FFFFFFFF}（255/255）；电量填充是绿色 {@code #24B232}。</p>
 *
 * <p>整排渐变的上色口径是「把系统渲染结果当 alpha 遮罩，再铺一层渐变」：本体和数字都不透明时会被
 * 压成同一个颜色。vc590 又把电池非透明像素 alpha 拉满（避免电池比相邻图标浅），vc478 再把亮字形
 * 像素压到 alpha 64 补数字——两者叠加后整颗电池（含数字）都变成约 25% alpha：电量高时本体还偏亮，
 * 数字勉强能看出；低电量本体是暗底，数字与背景同色直接消失（用户 2026-12-05 反馈 20% 时上色状态
 * 看不见数字、不上色可见）。</p>
 *
 * <p>这里改成：把「不透明 + 中性白」的字形像素从遮罩里摘出来单独成层，用系统原色（白）画在渐变
 * 本体之上；本体保持原有上色口径。低电量暗底上是白字，高电量亮填充上也是白字，任何电量都可读。</p>
 */
public final class StatusIconBatteryGlyph {

    /** 字形像素的 alpha 下限：本体 69、描边约 153、数字 255，取 200 可把两者分开。 */
    public static final int GLYPH_MIN_ALPHA = 200;

    /** 字形像素亮度下限（0..255）；电量填充绿色约 121、灰底约 106。 */
    public static final int GLYPH_MIN_LUMA = 217;

    /** 允许的色度差（max-min）；绿色填充 #24B232 的色差 142，白色为 0。 */
    public static final int GLYPH_MAX_CHROMA = 24;

    /** 边缘内缩像素数：电池外框描边贴着边界，字形落本体内部。 */
    public static final int EDGE_INSET = 3;

    /** 字形像素占不透明像素的上限比例；超过说明整颗图标都不透明（无法区分本体与字形）。 */
    public static final float MAX_GLYPH_RATIO = 0.45f;

    /**
     * vc611: 未充电时电量填充本身可能是白色不透明块，会被「中性白 + 高 alpha」误判成数字。
     * 数字是几个小连通块，填充是一条横向大块；按连通块尺寸把大块还回本体渐变遮罩。
     */
    public static final float GLYPH_MAX_COMPONENT_W = 0.28f;
    public static final float GLYPH_MAX_COMPONENT_H = 0.42f;

    /** 连通块面积超过整图标这一比例时也视为填充块（数字是小笔画）。 */
    public static final float GLYPH_MAX_COMPONENT_AREA = 0.04f;

    /**
     * 未充电时深色数字会把白色填充条切成多个小连通块，单看连通块尺寸会漏判。
     * 填充条在每一行横向覆盖很宽，数字笔画覆盖了也改变不了这一特征；
     * 覆盖率超过该比例的整行候选像素都还回本体遮罩。
     */
    public static final float FILL_ROW_COVERAGE = 0.25f;

    /** Full-charge digit holes are solid white blobs, not thin white strokes. */
    public static final float GLYPH_SOLID_HOLE_DENSITY = 0.55f;

    private StatusIconBatteryGlyph() {
    }

    /** 亮度（0..255），与模块内其它口径一致：299R + 587G + 114B。 */
    public static int luma(int argb) {
        int r = (argb >> 16) & 0xff;
        int g = (argb >> 8) & 0xff;
        int b = argb & 0xff;
        return (299 * r + 587 * g + 114 * b) / 1000;
    }

    /** 是否是「电量数字」候选像素：足够不透明、够亮、是中性白、并且不在贴边描边上。 */
    public static boolean isGlyphCandidate(int argb, int x, int y, int w, int h) {
        if (((argb >>> 24) & 0xff) < GLYPH_MIN_ALPHA) return false;
        if (x < EDGE_INSET || y < EDGE_INSET || x >= w - EDGE_INSET || y >= h - EDGE_INSET) {
            return false;
        }
        int r = (argb >> 16) & 0xff;
        int g = (argb >> 8) & 0xff;
        int b = argb & 0xff;
        int mx = Math.max(r, Math.max(g, b));
        int mn = Math.min(r, Math.min(g, b));
        if (mx - mn > GLYPH_MAX_CHROMA) return false;
        return (299 * r + 587 * g + 114 * b) / 1000 >= GLYPH_MIN_LUMA;
    }

    /**
     * 把字形像素从 {@code pix} 里摘出来写进 {@code glyphOut}（同尺寸，0 表示非字形），
     * 并在 {@code pix} 中把它们的 alpha 清零，使其不再参与渐变遮罩。
     *
     * @return 分离出的字形像素数；0 表示没有分离（调用方按常规整块上色）
     */
    public static int split(int[] pix, int w, int h, int[] glyphOut) {
        if (pix == null || glyphOut == null || w <= 0 || h <= 0) return 0;
        int n = w * h;
        if (pix.length < n || glyphOut.length < n) return 0;
        int opaque = 0;
        for (int i = 0; i < n; i++) {
            if ((pix[i] >>> 24) != 0) opaque++;
            glyphOut[i] = 0;
        }
        if (opaque == 0) return 0;
        int glyphs = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                int p = pix[i];
                if (!isGlyphCandidate(p, x, y, w, h)) continue;
                glyphOut[i] = p;
                pix[i] = p & 0x00ffffff;
                glyphs++;
            }
        }
        if (glyphs == 0) return 0;
        // vc611: 先按行覆盖率摘掉填充带（深色数字会把它切成多个小连通块）。
        int[] rowRun = new int[h];
        for (int y = 0; y < h; y++) {
            int run = 0;
            int maxRun = 0;
            for (int x = 0; x < w; x++) {
                if (glyphOut[y * w + x] != 0) {
                    run++;
                    if (run > maxRun) maxRun = run;
                } else {
                    run = 0;
                }
            }
            rowRun[y] = maxRun;
        }
        int rowLimit = Math.max(4, (int) (w * FILL_ROW_COVERAGE));
        for (int y = 0; y < h; y++) {
            if (rowRun[y] < rowLimit) continue;
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (glyphOut[i] == 0) continue;
                pix[i] = glyphOut[i];
                glyphOut[i] = 0;
            }
        }
        glyphs = 0;
        for (int i = 0; i < n; i++) if (glyphOut[i] != 0) glyphs++;
        if (glyphs == 0) return 0;
        // vc611: 再按连通块过滤「假数字」——未充电时白色电量填充是宽扁大块，不能单独画白。
        boolean[] seen = new boolean[n];
        int[] stack = new int[n];
        for (int i = 0; i < n; i++) {
            if (glyphOut[i] == 0 || seen[i]) continue;
            int top = 0;
            stack[top++] = i;
            seen[i] = true;
            int[] comp = new int[n];
            int cc = 0;
            int minX = w, maxX = 0, minY = h, maxY = 0, cnt = 0;
            while (top > 0) {
                int cur = stack[--top];
                comp[cc++] = cur;
                int cx = cur % w;
                int cy = cur / w;
                if (cx < minX) minX = cx;
                if (cx > maxX) maxX = cx;
                if (cy < minY) minY = cy;
                if (cy > maxY) maxY = cy;
                cnt++;
                int[] nb = {cur - 1, cur + 1, cur - w, cur + w};
                for (int q = 0; q < 4; q++) {
                    int j = nb[q];
                    if (j < 0 || j >= n) continue;
                    if (q == 0 && cx == 0) continue;
                    if (q == 1 && cx == w - 1) continue;
                    if (glyphOut[j] == 0 || seen[j]) continue;
                    seen[j] = true;
                    stack[top++] = j;
                }
            }
            int boxW = maxX - minX + 1;
            int boxH = maxY - minY + 1;
            boolean tooWide = boxW > Math.max(w, h) * GLYPH_MAX_COMPONENT_W;
            boolean tooTall = boxH > Math.max(w, h) * GLYPH_MAX_COMPONENT_H;
            boolean tooLarge = cnt > n * GLYPH_MAX_COMPONENT_AREA;
            float solidity = (float) cnt / (float) (boxW * boxH);
            boolean solidBlob = boxW >= 4 && boxH >= 6
                    && solidity >= GLYPH_SOLID_HOLE_DENSITY;
            boolean solidHole = solidBlob;
            if (tooWide || tooTall || tooLarge || solidHole) {
                // 整块还回本体：让它跟随整排渐变，而不是被画成系统白色。
                for (int k = 0; k < cc; k++) {
                    int j = comp[k];
                    if (glyphOut[j] != 0) {
                        pix[j] = glyphOut[j];
                        glyphOut[j] = 0;
                    }
                }
            }
        }
        glyphs = 0;
        for (int i = 0; i < n; i++) if (glyphOut[i] != 0) glyphs++;
        if (glyphs == 0) return 0;
        if (glyphs > opaque * MAX_GLYPH_RATIO) {
            // 无法区分本体与字形（整颗都不透明），按原样还回去，避免把这颗图标的上色关掉。
            for (int i = 0; i < n; i++) {
                if (glyphOut[i] != 0) {
                    pix[i] = glyphOut[i];
                    glyphOut[i] = 0;
                }
            }
            return 0;
        }
        return glyphs;
    }

    /**
     * 充电态专用：只提取「不透明 + 中性白」的像素作为数字层，不做行/连通块过滤。
     * 充电时填充是绿色或红色，不会与白色数字混淆。
     */
    public static int extractWhite(int[] pix, int w, int h, int[] glyphOut) {
        if (pix == null || glyphOut == null || w <= 0 || h <= 0) return 0;
        int n = w * h;
        if (pix.length < n || glyphOut.length < n) return 0;
        int count = 0;
        for (int i = 0; i < n; i++) {
            glyphOut[i] = 0;
            int p = pix[i];
            if (((p >>> 24) & 0xff) < GLYPH_MIN_ALPHA) continue;
            int r = (p >> 16) & 0xff, g = (p >> 8) & 0xff, b = p & 0xff;
            int mx = Math.max(r, Math.max(g, b));
            int mn = Math.min(r, Math.min(g, b));
            if (mx - mn > GLYPH_MAX_CHROMA) continue;
            if (luma(p) < GLYPH_MIN_LUMA) continue;
            glyphOut[i] = p;
            pix[i] = p & 0x00ffffff;
            count++;
        }
        return count;
    }

    /**
     * vc632: 插拔瞬间电池位图会把整条电量填充画成中性白。extractWhite 会把这条填充当字形
     * 原样画白；split() 的行/连通块/实心块过滤又把真实数字笔画（实心 "8"/"7"）也还回遮罩，
     * 造成数字与本体同色。这里只保留「宽行填充」过滤：行内中性白连续宽度超过
     * FILL_ROW_COVERAGE 的整行还回本体，其余中性白像素照常作为数字层画回系统原色。
     */
    public static int extractWhiteDigits(int[] pix, int w, int h, int[] glyphOut) {
        if (pix == null || glyphOut == null || w <= 0 || h <= 0) return 0;
        int n = w * h;
        if (pix.length < n || glyphOut.length < n) return 0;
        int count = extractWhite(pix, w, h, glyphOut);
        if (count == 0) return 0;
        int rowLimit = Math.max(4, (int) (w * FILL_ROW_COVERAGE));
        for (int y = 0; y < h; y++) {
            int runStart = -1;
            for (int x = 0; x <= w; x++) {
                boolean glyph = x < w && glyphOut[y * w + x] != 0;
                if (glyph) {
                    if (runStart < 0) runStart = x;
                    continue;
                }
                if (runStart < 0) continue;
                int runLength = x - runStart;
                if (runLength >= rowLimit) {
                    // 只回退这一条宽白段；同一行里的短数字笔画仍然保留。
                    for (int rx = runStart; rx < x; rx++) {
                        int i = y * w + rx;
                        pix[i] = glyphOut[i];
                        glyphOut[i] = 0;
                    }
                }
                runStart = -1;
            }
        }
        // vc633: 有些 ROM 的未充电白填充是扁平横条（实测 17–21px 宽、1–8px 高），
        // 宽度可能低于行阈值，但仍不是数字。数字笔画实测约 18×26px，高窄。
        // 这里按连通块高度/长宽比剔除扁平横条，保留高窄数字。
        boolean[] seen = new boolean[n];
        int[] stack = new int[n];
        int[] comp = new int[n];
        for (int i = 0; i < n; i++) {
            if (glyphOut[i] == 0 || seen[i]) continue;
            int top = 0;
            stack[top++] = i;
            seen[i] = true;
            int cc = 0;
            int minX = w, maxX = 0, minY = h, maxY = 0;
            while (top > 0) {
                int cur = stack[--top];
                comp[cc++] = cur;
                int cx = cur % w;
                int cy = cur / w;
                if (cx < minX) minX = cx;
                if (cx > maxX) maxX = cx;
                if (cy < minY) minY = cy;
                if (cy > maxY) maxY = cy;
                int[] nb = {cur - 1, cur + 1, cur - w, cur + w};
                for (int q = 0; q < 4; q++) {
                    int j = nb[q];
                    if (j < 0 || j >= n) continue;
                    if (q == 0 && cx == 0) continue;
                    if (q == 1 && cx == w - 1) continue;
                    if (glyphOut[j] == 0 || seen[j]) continue;
                    seen[j] = true;
                    stack[top++] = j;
                }
            }
            int boxW = maxX - minX + 1;
            int boxH = maxY - minY + 1;
            boolean flatStripe = boxH < Math.max(6, (int) (h * 0.16f))
                    || boxW > boxH * 1.5f;
            boolean tooLarge = cc > n * 0.08f;
            boolean tooWide = boxW > Math.max(w, h) * 0.35f;
            boolean tooTall = boxH > h * 0.85f;
            if (flatStripe || tooLarge || tooWide || tooTall) {
                for (int k = 0; k < cc; k++) {
                    int j = comp[k];
                    if (glyphOut[j] != 0) {
                        pix[j] = glyphOut[j];
                        glyphOut[j] = 0;
                    }
                }
            }
        }
        count = 0;
        for (int i = 0; i < n; i++) if (glyphOut[i] != 0) count++;
        return count;
    }

    /** 空槽填充的实测 alpha 约 69；外框描边约 122；电量填充约 220；电量数字 255。 */

    public static final int BODY_EMPTY_ALPHA = 69;

    /** 高于这个 alpha 的像素（外框描边 122、电量填充 220）直接满色。 */
    public static final int BODY_BRIGHT_FROM = 110;

    /** vc635: 空槽 alpha 上限约 105，提亮未填充条但保留 2× 以上亮度差。 */
    public static final int BODY_DIM_ALPHA = 110;
    public static final int BODY_DIM_BOOST = 36;

    /**
     * vc595: 电池本体分成「填充/描边」与「空槽」两档，保住电量条。
     *
     * <p>真机实测（PHK110 / ColorOS16，{@code battery_icon_view} 91×56 共 5096 像素）：
     * 空槽是<b>白色 alpha 69</b>（2384 px）、外框描边白色 alpha≈122（129 px）、电量填充是
     * <b>绿色 alpha≈220</b>（400 px，如 {@code #DC69CB73}）、电量数字白色 alpha 255。
     * 空槽与填充的亮度都是满值，<b>只能按 alpha 区分</b>——按亮度或颜色分类都会把这颗电池
     * 判成「整块不透明」，真机实测已排除。</p>
     *
     * <p>vc590 把所有非透明像素 alpha 拉满：虽然解决了「电池比相邻图标浅」，但也把空槽和填充
     * 压成同一层，开色后 7% 的电量看起来像满电（用户 2026-12-05 反馈：关色时只有一小段绿色）。
     * 现在空槽保留系统自身的 27% 透明度，描边与电量填充拉满，开色后的电量条长短与关色一致；
     * 电量数字由字形层单独绘制。</p>
     */
    public static int bodyAlpha(int alpha) {
        if (alpha <= 0) return 0;
        if (alpha >= BODY_BRIGHT_FROM) return 0xff;
        // vc635: 只提亮空槽/未填充部分，填充与描边仍满色；保留 255 vs 105 的亮度差。
        return Math.min(BODY_DIM_ALPHA, alpha + BODY_DIM_BOOST);
    }
}
