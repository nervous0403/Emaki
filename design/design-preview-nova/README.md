# EhViewer Nova · Folio 原型（手机 + 平板双视口）

> 分支：`design/responsive-redesign`（从 `main` 切出）· 2026-12-23
> 仅设计稿与规范（HTML/CSS/JS + PNG），**未改动任何业务代码**。原型基于现有功能 1:1 重排，全新视觉方向：**画廊杂志 / 编辑风「Folio」**。

## 为什么要重做

现有 `docs/design-preview/`（Ink & Jade v1，已在阶段 4c 全屏落地）是**纯手机单栏**布局：隐藏式左抽屉、FAB 主导航、药丸卡片，无任何平板适配代码（无 `WindowSizeClass` / `Rail` / 双栏）。本原型在同一批功能上给出：

- **全新视觉**：暖纸 / 暖墨三套主题 + 朱砂单一强调色；宋体大标题 + 等宽眉题 / 数字 + 黑体正文的编辑排版；封面优先（3:4 无遮挡）网格卡；发丝描边替代重阴影。
- **手机 + 平板一套骨架**：`Compact <600dp` / `Medium 600–839dp` / `Expanded ≥840dp`，底部导航 ↔ NavigationRail、单栏 ↔ 双栏主从、底部弹层 ↔ 居中对话框、阅读器单页 ↔ **双页对开**。

## 设计板索引

所有板均由 headless Chrome 从 `board.html` 渲染为 `png/board.png`（与 v1 流程一致）。

| 目录 | 内容 | 出图 |
| --- | --- | --- |
| [`00-design-system/`](00-design-system/) | 《Folio 设计系统规范 v2.0》：概念、三套主题色板 + 夜主题、字阶、形状 / 间距、组件与 Compose 映射、断点适配规则、与 Ink & Jade 对照、落地切片、验收清单（`README.md`、`tokens.json`） | `00-design-system/png/board.png`（1600×1735） |
| [`01-gallery-list/`](01-gallery-list/) | 画廊列表：手机浅色 / 手机深色 / 平板 Expanded（Rail + 列表 404dp + 详情副栏） | `01-gallery-list/png/board.png` |
| [`02-gallery-detail/`](02-gallery-detail/) | 画廊详情：手机浅色 / 手机深色 / 平板深色独立页（内容 840 居中 + 1.45fr/1fr 双列） | `02-gallery-detail/png/board.png` |
| [`03-reader/`](03-reader/) | 阅读器：手机玻璃浮层 / 阅读设置底部弹层 / 平板**双页对开**（Folio Spread + 缩略带） | `03-reader/png/board.png` |
| [`04-downloads/`](04-downloads/) | 下载：手机浅色列表 / 手机选择模式（墨色 Dock）/ 平板队列 + 任务详情双栏 | `04-downloads/png/board.png` |
| [`05-library/`](05-library/) | 收藏与历史：手机收藏 2 列网格 / 手机历史日期分组 / 平板深色 5 列网格 | `05-library/png/board.png` |
| [`06-settings/`](06-settings/) | 设置：手机设置首页 / 手机阅读设置（深色）/ 平板 canonical 双栏（336dp 分类 + 620dp 内容） | `06-settings/png/board.png` |
| [`07-drawer-nav/`](07-drawer-nav/) | 左抽屉导航（替代底部导航）：手机抽屉关闭（纸）/ 抽屉展开（墨）/ 宽矮窗口 844×390 关闭与展开 + 入口映射说明 | `07-drawer-nav/png/board.png` |

**查看方式**：直接用浏览器打开任一 `board.html`（可交互查看 CSS 细节）；或运行 `./render.sh` 重新生成全部 `png/board.png`：

```bash
cd docs/design-preview-v2
bash render.sh                    # 全部板
bash render.sh "" 03-reader       # 仅重渲染某一块
```

## 视觉与适配摘要

**视觉（详见 [00-design-system/README.md](00-design-system/README.md)）**

- 主题：纸 Paper（浅，`#F5F1E8` 暖纸）· 墨 Ink（深，`#12100E` 暖墨，默认）· 纯墨 Black（AMOLED）；阅读器专用夜主题 `#0A0908`。
- 强调色：朱砂 `#D9481F / #FF6B45`（主操作 / 选中 / 进度 / 当前导航）；语义色改为小圆点标签：松绿 = 已下载、梅紫 = 收藏、蓝灰 = 语言 / 已读、玫红 = 失败 / 删除；分类章保留 10 类原色。
- 字体：宋体（Noto Serif SC / `FontFamily.Serif`）标题 34 / 24 / 18；黑体界面正文 15 / 14 / 12；等宽（Source Code Pro）kicker 10、数字 11 tabular-nums。
- 形态：圆角 4 / 6 / 10 / 12 / 14 / 20 / 24 / 999；1dp 发丝描边；封面 3:4 永远无遮挡；星级 5 星部分填充（列表不显数值，详情保留 4.60 (128)）。

**布局（页面 × 视口）**

| 页面 | Compact（手机 390×844） | Medium（600–839dp） | Expanded（平板 1280×800） |
| --- | --- | --- | --- |
| 导航 | 底部导航 5 项 + 朱砂 FAB | NavigationRail 88dp + 单栏 | Rail 全量入口 + 双栏 |
| 画廊列表 | 2 列封面网格；push 详情 | Rail + 3–4 列 | Rail + 列表 404dp + 详情副栏（就地切换） |
| 画廊详情 | 单栏内联分区 | 单栏（最大宽 840） | 1.45fr 主列 + 1fr 侧列（信息 / 上传者 / 更多操作） |
| 下载 | 列表 + 选择 Dock | Rail + 单栏 | 队列列表 + 任务详情（45% 大号进度 / 页预览 / 标签） |
| 收藏 / 历史 | Library 三 tab；2 列网格 / 日期分组 | Rail + 3–4 列 | 4–6 列自适应网格（`Adaptive(176dp)`） |
| 设置 | 分组列表 | Rail + 单栏 | 分类 336dp + 内容 620dp（canonical） |
| 阅读器 | 单页 + 顶部胶囊 / 底部玻璃卡 + 28dp 设置弹层 | 单页或双页 | 双页对开 2×560dp + 底部玻璃条（缩略带 + 滑条） |
| 弹层 | 底部弹层 | 底部弹层 | 居中对话框（≤480dp）/ 侧栏；选择 Dock → 顶栏上下文条 |

**旧入口映射**：左抽屉 8 项 → 手机底部导航 4 项（画廊 / 订阅 / 收藏 / 下载）+「更多」；历史并入 Library 页 tab（收藏 / 历史 / 书签）；平板 Rail 直接展示全部 7 个主入口 + 设置 + 头像。其余功能（搜索面板、长按菜单、跳页、对话框、阅读器浮层、选择模式、标签管理、导入等）全部保留，仅换视觉与容器。

## 文件结构

```
docs/design-preview-v2/
├── README.md              本文件
├── folio.css              全部样式（三套主题 token、手机 / 平板边框、组件、设计板）
├── folio.js               图标、封面插画（3:4）、阅读页插画（2:3）、星级 / 头像原语
├── screens.js             15 个屏幕帧构建函数（手机 9 + 平板 6）
├── render.sh              headless Chrome 渲染：board.html → png/board.png
├── 00-design-system/      README.md + tokens.json + board.html + png/
└── 01-gallery-list/ … 06-settings/   board.html + png/
```

## 落地路线（确认原型后再实施，在 `main` 上滚动切片）

1. **S1 Token**：`NovaColors` 换三套 Folio 色值、`NovaTypography` 标题切 `FontFamily.Serif`、`NovaShapes` 降圆角（`NovaTokensTest` 对照 `tokens.json`）。
2. **S2 组件**：`FolioGalleryCard` / `FolioTabs` / `FolioPill` / `FolioMetaDot` / `FolioCategoryStamp` / `FolioRatingStars` / `FolioSelectionDock` / `FolioSettingRow` / `FolioReaderHud`。
3. **S3 自适应壳**：接入 `material3-adaptive` + `material3-window-size-class`，`NavigationSuiteScaffold`（底部导航 ↔ Rail）替换左抽屉。
4. **S4–S8 逐屏**：画廊列表网格 → 详情 `ListDetailPaneScaffold` → 阅读器玻璃 HUD + Expanded 双页对开 → 下载 / Library → 设置 canonical 双栏。
5. **S9 收尾**：弹层策略（底部弹层 ↔ 居中对话框）、edge-to-edge（配合阶段 6 `targetSdk 36`）、截图回归。

**约束**：不改 `domain` / `data` / ViewModel / 下载队列 / SpiderQueen；阅读器 GLView 渲染层不动；双页对开需复用页缓存并按真机性能决定是否保留。完整规范、风险与验收清单见 [00-design-system/README.md](00-design-system/README.md)。
