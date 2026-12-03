# ClockSeconds 状态栏图标上色 — 绘制性能优化方案（历史方案，已部分实施/结案）

> 生成 2026-11-27。目标：把 vc467 上色净开销从 4.13 个百分点压回 ~1.5，同时保持视觉与判定原则不变。本文件完全自包含，可直接转发。

## 1. 问题陈述（实测）
- vc467（修好 null NPE、图标真正上色）在 ab8b3a49 / ColorOS15 上，6 轮 gfxinfo：上色开 jank 均值 7.05%（5.95–8.33%），上色关 2.92%（2.45–3.91%），净开销 4.13 个百分点。
- vc466 历史同口径：上色开 3.34%、上色关 1.89%，净开销 1.45 个百分点。但 vc466 当时因 NPE 图标实际未上色（hits 恒 0），这个 1.45 不是真实上色开销。
- 用户问「是否解决下拉控制中心卡顿」：否。vc467 修的是不上色 bug，不是卡顿优化。本方案是新增的性能优化范围。

## 2. 热路径与开销点（源码定位：app/src/main/java/io/github/kelebao/colorosclockseconds/hook/ClockSecondsModule.java）
handleStatusIconDraw（:7237–7395）每帧、每个图标执行：
1. :7339 statusIconScratch：每个 View 一对 ARGB_8888 离屏 Bitmap，尺寸 w×h，已缓存复用（不是主要开销）。
2. :7341–7350 icon.eraseColor(0) + new Canvas(icon) + 反射 m.invoke(v, off) 把图标原样重绘到离屏。每帧一次反射调用 + 一次全画布清空，每个可见图标都做。
3. :7356–7365 icon.getPixels() 把 w×h 像素拷进 int[]，再逐像素扫到第一个非透明。注意：这个像素数组只用于判断「离屏是否为空」，判断完就丢，颜色并不在这里用。
4. :7372–7375 每帧为每个图标 new 一个 LinearGradient/RadialGradient/SweepGradient（statusIconGradientShader，:8056），坐标是「整条渐变带相对本图标的偏移」。
5. :7377–7382 每帧 new 两个 Paint（ANTI_ALIAS_FLAG），一个 setShader，一个 DST_IN，然后 drawRect + drawBitmap 做遮罩。
6. :7388 canvas.drawBitmap(tinted) 画回主画布，:7391 param.setResult(null) 阻止系统原绘制。

## 3. 优化项（按收益/风险排序；全部不触碰判定原则）
### P0 — 缓存渐变 shader 与 Paint（收益中高，风险低）
- 现状：每帧每图标 new shader + 2 个 Paint。Gradient 对象构造涉及 native 分配，是每帧固定成本。
- 做法：渐变带（stops/dir/GRAD_LEFT/TOP/W/H）不变时，shader 只需构造一次。每次 collectStatusIconGroup 重建渐变带时（:7977–7994），把「以渐变带自身坐标 (0,0,band,height) 构建的 shader」和 fill/mask 两个 Paint 缓存为静态对象；绘制时对每图标用 Canvas.translate(loc[0], loc[1]) 把图标坐标系对齐到渐变带坐标系，直接复用同一 shader，不再按图标偏移重建。
- 关键约束：shader 必须挂在同一个 Paint 上复用；Canvas 的 translate 要 save/restore 配对，避免污染主画布。
- 风险：mesh/radial/sweep 等特殊方向的 shader 也走 statusIconGradientShader，需要确认 translate 后视觉完全一致（回归时逐方向截图）。

### P1 — 用 drawRect 是否为空替代 getPixels 全量扫描（收益中，风险低）
- 现状：:7361 getPixels 拷 w×h 个像素 + Java 层逐像素循环，只为了判断「图标有没有内容」。
- 做法：优先用更轻的判空：离屏绘制后用 Canvas.getClipBounds/quickReject 无法直接判像素，改用「小尺寸采样」——只取中心区域若干点（如 5×5 网格）的像素判断，或复用一个 1×1 的缩放副本 getPixel。若采样判定「可能有内容」再走全量；对绝大多数有内容的图标，采样即可提前返回，省掉全量 getPixels。
- 风险：极端情况下（图标内容只在边角、中心为空）可能误判为空。缓解：采样点覆盖边角+中心共 9 点，且保留一次全量兜底（仅当 9 点全透明时）。
- 注：此项要配合真机截图确认没有图标消失。

### P2 — 反射方法缓存（收益中低，风险低）
- 现状：drawMethodForTint（:7401）每帧对同一个 View 反复 getClass/getDeclaredMethod/遍历父类。
- 做法：把「View 类 → 可安全调用的 superclass draw 方法」缓存进 WeakHashMap<Class<?>, Method>，跨帧复用。首次仍走原逻辑。
- 风险：低；方法本身不变，缓存只是避免重复反射查找。

### P3 — 合并离屏双缓冲为单次 drawBitmap（收益中，风险中）
- 现状：先画 icon 到离屏，再画渐变矩形 + DST_IN 到 tinted，再 drawBitmap 到主画布，共 3 次全尺寸绘制。
- 做法：若视觉允许，把「渐变 rect + DST_IN 图标」改成一次 ColorFilter（对线性 horizontal 渐变，可用预计算的逐图标纯色 + PorterDuffColorFilter SRC_IN），省掉 shader + DST_IN。但这会改变「每图标内部也有渐变」的视觉，需要用户拍板是否接受。
- 风险：中高，涉及视觉变化，默认不做，列作可选项。

## 4. 建议实施顺序
1. 先做 P0 + P2（纯结构优化，不改视觉），重建装机，跑 on/off jank 对比 + 通知栏/控制中心/锁屏三页截图。
2. 若净开销仍 > 2.5，再叠加 P1，重复验证。
3. P3 仅在用户明确接受视觉变化时做。

## 5. 验证口径（必须全部满足才算优化成功）
- jank：沿用 _perf466_on.sh/_perf466_off.sh 口径（gfxinfo reset → 右侧下拉 → 6 轮），新脚本结果落 _perf468_*.txt。目标：上色净开销 ≤ 2.5 个百分点（即上色开均值 ≤ 5.4% 若基线仍 2.9%）。
- 功能：跨 ColorOS15（ab8b3a49）+ ColorOS16（65DUBAJFWKWSVGXS）两机；正常状态栏 / 通知栏页 / 控制中心页三页截图，右侧图标整排渐变、App 通知图标不误伤、控制中心 tile 不变色。
- 门禁：gradle clean assembleModernDebug + assembleRelease + testLegacyDebugUnitTest + check_i18n.py 全过；debug/release 4 包重出。
- 安全：性能脚本改为「每轮下拉后只 killall SystemUI 一次或不 kill」，避免 12 轮 killall 触发 LSPosed 安全模式；若触发，按通知指引重启设备退出，不改 LSPosed 配置。

## 6. 明确不做
- 不改判定原则（按 SystemUI 结构+几何、App 通知图标排除、绘制层兜底只给确认元素）。
- 不做硬编码机型表、不跳门禁、不做 git tag/Release/Repo 更新（铁律）。
- P3 视觉变更未经用户确认不做。

## 7. 结案状态（更新 2026-12-04）

- 原文中的 P0+P2 / P2-only 方案已经尝试，但会导致右侧图标整排上色失效，已完整回滚；`Method` 不能按类跨 hook 缓存，shader 平移也会破坏波形渐变。
- 最终交付的是 **Paint 复用优化**（同口径 jank on/off 净差在噪声内），vc468 四包与两机截图回归已完成。
- P1 的采样判空与 P3 的视觉变更都没有实施；若未来还要继续压开销，需要重新出方案并重新确认，不能把本文件当作当前待办。
