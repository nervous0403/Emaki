# Roborazzi 截图基线

本目录是 Emaki 的 Roborazzi 视觉回归基线（PNG 入库，当前 286 张：E8-02 后 270 张 + E9-01 动图关键态 3 张 + E9-03 搜索排序面板 2 张与屏蔽上传者列表 2 张 + E9-02 诊断包对话框 2 张 + 超宽矮窗口壳层 1 张 + 左侧抽屉导航壳层 2 张 + E9-05 缩略带缩略图/自动翻页暂停/横屏手机对开 3 张 + 列表已读进度 2 张）。
矩阵完整性由 `app/src/test/kotlin/com/emaki/app/ScreenshotCoverageTest.kt` 守护。

## 生成环境

| 项 | 取值 |
| --- | --- |
| 生成方式 | Robolectric JVM + Roborazzi（`@GraphicsMode(NATIVE)`，无模拟器/无真机） |
| JDK | 21（本地 jbr-21.0.11；CI 为 Temurin 21） |
| Gradle / AGP / Kotlin | 9.6.0 / 9.5.3 / 2.2.10（见 `gradle/libs.versions.toml`） |
| Robolectric / Roborazzi | 4.18.1 / 1.82.0（`sdk = [36]`） |
| Compose BOM | 2026.06.01（Material 3 + Adaptive） |
| 首次生成 | 2026-12-25，Windows 10 x64；CI 在 `ubuntu-latest` 使用同版本工具链执行 `verifyRoborazziDebug` |
| 时区 | 单测 JVM 固定 `Asia/Shanghai`（`app/build.gradle.kts` 的 `unitTests.systemProperty("user.timezone")`），保证下载/书签时间文案跨平台一致 |
| 夹具 | 固定日期 / 固定标题 / 无网络加载（封面与预览显示占位图） |

### 视口限定符与像素尺寸

| 档位 | Robolectric qualifiers | 输出尺寸 | 使用场景 |
| --- | --- | --- | --- |
| Compact（手机） | `zh-rCN-w390dp-h844dp-xhdpi` | 780×1688 | 全部手机页面与 Shell |
| Medium（小平板） | `zh-rCN-w700dp-h900dp-xhdpi` | 1400×1800 | Shell / 设置 / 下载 / 资料库抽样 |
| Expanded（平板） | `zh-rCN-w1280dp-h800dp-xhdpi` | 2560×1600 | 详情 / 设置 / 下载 / 资料库 / 壳层双栏 |
| Expanded 阅读对开 | `zh-rCN-w1280dp-h800dp-mdpi` | 1280×800 | 阅读器双页对开（与 E5-03 基线一致） |
| Expanded 列表主栏 | `zh-rCN-w404dp-h800dp-xhdpi` | 808×1600 | 画廊 404dp 主栏（`gallery_expanded_list_*`） |
| 组件画廊 | `zh-rCN-w390dp-h1750dp-xhdpi` | 780×3500 | `component_gallery_*` 设计系统长页 |
| 200% 字体 | `zh-rCN-w390dp-h844dp-xhdpi` + `fontScale = 2.0f` | 780×1688 | `a11y_font200_{gallery,detail,reader_hud,settings,downloads}_paper.png` |
| RTL 镜像 | `zh-rCN-w390dp-h844dp-xhdpi` + `LocalLayoutDirection.Rtl` | 780×1688 | `a11y_rtl_{shell,settings,downloads}_paper.png` |

> 自 E8-02 起模块提供 `values-en` / `values-zh-rTW`，所有 Robolectric 测试 qualifiers 与 `src/test/resources/robolectric.properties` 固定 `zh-rCN`，避免默认英文系统资源改变既有中文断言与基线。

## 命令

```bash
# 校验（CI 同款，不写入基线）
./gradlew :app:verifyRoborazziDebug

# 重新录制全部基线（会覆盖本目录 PNG，请逐张 review diff）
./gradlew :app:recordRoborazziDebug

# 仅重录截图测试类（配合新增用例时避免矩阵守卫提前失败）
./gradlew :app:recordRoborazziDebug --tests "com.emaki.app.*ScreenshotTest"
```

完整门禁（与 CI 对应）：`assembleDebug` → 单测（含 Konsist 与 `ScreenshotCoverageTest`）→
`verifyRoborazziDebug` → `lintDebug`。

## 约定

- **不要手改 PNG**；改视觉后重录并人工对照 `design/design-preview-nova/*/png/board.png` 与
  `design/folio/tokens.json`，同步更新走查清单中的结论。
- 新增/改名基线时同步更新 `ScreenshotCoverageTest` 的矩阵与关键态清单，否则 `testDebugUnitTest` 失败。
- 已知环境差异：Robolectric 内置字体不含 CJK 衬线字面，中文标题在基线中回退为系统无衬线/粗体；
  生产代码按 token 使用 `FontFamily.Serif`，真机渲染差异与 OEM 回退纳入 E8-04 机型冒烟（见走查清单 A1）。
- CI 固定 JDK / Robolectric / Roborazzi 版本，不做像素阈值豁免；若跨平台出现像素差异，优先统一工具链版本而不是放宽阈值。
