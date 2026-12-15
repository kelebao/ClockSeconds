# ClockSeconds 出包规范（debug / release 双版本）

适用范围：从 2026-11-23 起，ClockSeconds 每次构建交付都按本规范执行。此文档自包含，不依赖其它模板或外部说明。

## 1. 版本口径与四包清单

- **基础 versionName**（app/build.gradle.kts 中的 versionName）必须是纯数字点分版本，例如 `1.7.96`；发布主题、日期、修复描述只能写进 Release 正文和文档。
- **APK manifest versionName** 允许由基础版本加后缀组成：`-api102` 表示 modern flavor，`-test.clockprobe` 表示 debug buildType；两者可叠加。模块仓库 tag / 主仓库 tag 只使用基础 versionName，不带这些后缀。
- **versionCode** 是纯数字，每次交付必须严格递增，且由独立来源（发布 tag 或显式基线参数）校验，不能只和当前 Gradle 文件互相对照。

| 用途 | 变体 | APK manifest applicationId | APK manifest versionName | 诊断功能 |
|---|---|---|---|---|
| debug / 测试抓 bug | API102 / modern | `io.github.kelebao.colorosclockseconds.modern` | `<base>-api102-test.clockprobe` | 全部开启 |
| debug / 测试抓 bug | legacy | `io.github.kelebao.colorosclockseconds` | `<base>-test.clockprobe` | 全部开启 |
| release / 正式精简 | API102 / modern | `io.github.kelebao.colorosclockseconds.modern` | `<base>-api102` | 全部关闭 |
| release / 正式精简 | legacy | `io.github.kelebao.colorosclockseconds` | `<base>` | 全部关闭 |

交付文件名必须同时带 versionCode 和基础 versionName（禁止再用 `app-modern-debug.apk` 这类没有版本号的通用文件名）。

统一命名（与 `dist/` 实际产物一致）：

- modern / api102 debug：`ClockSeconds-vc<versionCode>-<versionName>-api102-test.clockprobe.apk`
- legacy debug：`ClockSeconds-vc<versionCode>-<versionName>-test.clockprobe.apk`
- modern / api102 release：`ClockSeconds-vc<versionCode>-<versionName>-api102.apk`
- legacy release：`ClockSeconds-vc<versionCode>-<versionName>.apk`

交付目录为 `dist/vc<versionCode>/`。

以已归档版本 vc790 / 1.7.96 为例，四个交付包必须是：

- `dist/vc790/ClockSeconds-vc790-1.7.96-api102-test.clockprobe.apk`
- `dist/vc790/ClockSeconds-vc790-1.7.96-test.clockprobe.apk`
- `dist/vc790/ClockSeconds-vc790-1.7.96-api102.apk`
- `dist/vc790/ClockSeconds-vc790-1.7.96.apk`
- `dist/vc790/SHA256SUMS`（四包哈希与同目录文件一一对应）

Gradle 原始输出仍为 `app-<flavor>-<buildType>.apk`，由交付步骤复制成上述带版本号的名字；门禁脚本按原始路径校验，不受复制件影响。

两套包必须基于同一个 versionCode 和同一个基础 versionName。交付时两套都要 present / 说明，不能只给 release 或只给 debug。

## 2. 可复现工具链

- JDK 17 或 21；Android SDK Platform 35；**Build-Tools 固定 35.0.0**（Gradle 与门禁断言同一版本）。
- 显式设置 `PYTHON_BIN`，不要依赖 PATH 中的随机解释器。CI 使用 Python 3.12 并设 `PYTHON_BIN=python3`。
- 本机需要覆盖 build-tools 时，必须显式设置 `ANDROID_BUILD_TOOLS_VERSION` 并在交接记录说明原因；门禁会打印实际目录。
- 签名参数从本机 `.secrets/keystore.properties` 载入，字段模板见 `tools/keystore.properties.template`：`storePassword`、`keyAlias`、`keyPassword` 对应 Gradle 的 `RELEASE_STORE_PASSWORD`、`RELEASE_KEY_ALIAS`、`RELEASE_KEY_PASSWORD`；`RELEASE_KEYSTORE_FILE` 指向本机keystore。真实值绝不提交。

本地门禁示例（路径均为占位符）：

```bash
set -a
. ./.secrets/keystore.properties
set +a
export PYTHON_BIN=/path/to/python3
export ANDROID_HOME=/path/to/android-sdk
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export ANDROID_BUILD_TOOLS_VERSION=35.0.0
export RELEASE_KEYSTORE_FILE=/path/to/release.jks
export RELEASE_STORE_PASSWORD="$storePassword"
export RELEASE_KEY_ALIAS="$keyAlias"
export RELEASE_KEY_PASSWORD="$keyPassword"
bash tools/verify_four_packages.sh 790 1.7.96
```

## 3. debug / test 包的硬性规则

debug/test 包是给用户或测试人员复现、抓日志、回传诊断用的包，必须满足：

1. `BuildConfig.ENABLE_DIAGNOSTICS = true`（debug buildType 已配置）。
2. versionName 必须带 `-test.clockprobe`，用户和我在真机上看到这个后缀就能确认是调试包。
3. 所有诊断、探测、自检、抓 bug 功能只放这里，包括「诊断与工具」卡片、运行诊断、复制诊断结果、时钟探测 / 通知栏时间体检 / QS 诊断、状态栏图标体检、桌面组件自检、`widgetCheck` 并入诊断 JSON、掉色事件记录明细及后续新增调试面板。
4. debug/test 包可以比 release 大，这是预期行为（未混淆、未裁剪、诊断代码完整）。
5. debug 包沿用与 release 相同的正式签名配置，否则无法覆盖用户已安装的正式签名包。
6. 覆盖安装 debug/release 包后必须重启 SystemUI 或重启设备；`adb shell am force-stop com.android.systemui` 后核对 PID 是否变化，不变时重启设备。

## 4. release / 正式包的硬性规则

release 包是面向普通用户的精简包，必须满足：

1. `BuildConfig.ENABLE_DIAGNOSTICS = false`（release buildType 已配置）。
2. R8 / 代码裁剪 / 资源压缩开启。
3. APK manifest versionName 不带 `-test.clockprobe`；modern 仍带 `-api102`。
4. 不显示、不写入、不携带调试诊断能力：运行诊断、复制诊断、时钟探测卡、状态栏图标体检明细、桌面组件自检明细、掉色事件明细、`widgetCheck` 心跳键等必须从 DEX / 字符串 / UI 中裁掉。
5. 功能修复本身可以保留，但用于抓 bug 的 UI、JSON 字段、日志/计数写盘必须只在 debug 生效。
6. release 包应明显小于 debug/test 包；这是正常现象，不是漏打功能。

## 5. 构建与验证清单

每次出包按以下顺序验证：

1. 同一版本同时跑四个 `assemble`（modern/legacy × debug/release）与四个单测任务。
2. 门禁先跑独立版本递增校验：CI fetch tags 后从发布 tag 取基线；无 tag 环境需显式传 `CLOCKSECONDS_BASELINE_VERSION_CODE` / `CLOCKSECONDS_BASELINE_VERSION_NAME`。
3. 门禁自动跑发布工具 unittest、门禁辅助 unittest、`check_i18n.py`（键数以 `values/strings.xml` 为唯一基准，并检查占位符与空翻译）。
4. 用 `aapt2 dump badging` 逐包核对 applicationId 与 versionName：legacy 包名无后缀，modern 包名带 `.modern`；后缀组合严格按第 1 节表格。
5. 真机核对：debug 包能看到「诊断与工具」和更新后的自检字段；release 包看不到诊断/探测卡。
6. DEX/字符串抽查：debug 包含 `RUN_DIAGNOSTIC` / `buildDiagnostic` / `widgetCheck`；release 这些字符串应为 0 或已被裁剪。
7. present / 交付时明确标注：哪个是 debug/test（抓 bug 用），哪个是 release（正式精简用）。
8. 归档后运行 `VERIFY_DIST_REQUIRED=1 bash tools/verify_four_packages.sh <versionCode> <versionName>`：`verify_dist.py` 会核对 dist 目录恰好 4 个 APK、文件名、SHA256SUMS 与构建输出 SHA-256 一致。
9. 打 git tag、发 GitHub Release、更新 Xposed-Modules-Repo 仍必须先取得用户明确确认；本规范不授权发版。

## 6. 既往问题复盘

vc425 曾把 release 包误称作“测试包”交付：release 包只有约 709 KB / 705 KB，因为没有诊断代码；debug/test 包约 1.1 MB，带完整诊断和自检。以后不再这样混用命名：带 `-test.clockprobe` 的才是调试/测试包。
