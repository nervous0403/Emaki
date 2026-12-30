# Folio · 设计系统规范 v2.0（画廊杂志 / 编辑风）

> 适用于 EhViewer Nova 手机与平板双视口原型。视觉板：`png/board.png`；机器可读 token：`tokens.json`；逐屏稿：`../01-gallery-list` … `../06-settings`。
> 本规范是 `docs/design-preview/00-design-system`（Ink & Jade v1.0）的**全新视觉方向**，不是调色迭代：布局骨架、字体角色、色彩语义与组件形态均重新定义，但**功能与信息架构 1:1 保留**。

## 0. 设计概念

把阅读器/画廊应用做成一本书或一本杂志（Folio = 对开本）：

1. **内容优先**：封面插画是页面主角，无遮挡、3:4 大幅、不叠任何标签；界面外壳退到后面，只在必要处出现。
2. **纸与墨的层级 + 单一强调色**：三套主题（纸 Paper / 墨 Ink / 纯墨 Black）只使用暖中性色阶 + 发丝描边；唯一的强调色是**朱砂**（主操作 / 选中 / 进度 / 当前导航），其余语义色只以小圆点出现。
3. **编辑排版**：宋体（衬线）负责大标题与章节标题，黑体负责界面正文，等宽字体负责眉题（kicker）、日期、计数与速度——形成杂志式的"标题—正文—图注"三层节奏。
4. **一套 token，两套骨架**：同一套组件在手机（底部导航 + 单栏 + 底部弹层）与平板（NavigationRail + 双栏主从 + 居中对话框 + 阅读器双页对开）之间响应式切换；断点用 Compose Material 3 Adaptive 的 WindowSizeClass。

## 1. 颜色 Token（三套主题 + 夜主题）

| 语义 | 纸 Paper（浅） | 墨 Ink（深，默认） | 纯墨 Black（AMOLED） |
| --- | --- | --- | --- |
| background 页面底 | `#F5F1E8` | `#12100E` | `#000000` |
| surface 输入框 / 弹层 | `#FCFAF5` | `#1A1715` | `#0F0D0C` |
| card 卡片 | `#FFFDF9` | `#1D1A17` | `#14110F` |
| card2 次级块 / 图标底 | `#EDE7DA` | `#26221E` | `#1D1916` |
| card3 开关轨道 | `#E4DDCD` | `#2E2924` | `#25201C` |
| border 发丝描边 | `#E2DACC` | `#2C2722` | `#26221E` |
| borderStrong 强描边 | `#C9BFAC` | `#413B33` | `#38322B` |
| text 主文字 | `#191612` | `#F3EFE6` | `#F3EFE6` |
| textSecondary | `#5E574B` | `#B3AB9C` | `#B3AB9C` |
| textTertiary | `#91897A` | `#7E766A` | `#7E766A` |
| primary 朱砂 | `#D9481F` | `#FF6B45` | `#FF6B45` |
| onPrimary | `#FFF6EF` | `#2B0F06` | `#2B0F06` |
| primarySoft | `#FBE6DD` | `rgba(255,107,69,.14)` | `rgba(255,107,69,.14)` |
| star 评分星 | `#C98A1B` | `#E5B04C` | `#E5B04C` |
| pine 已下载 | `#2E7D5B` | `#6FC79B` | `#6FC79B` |
| plum 收藏 | `#7A4BB5` | `#B79CFF` | `#B79CFF` |
| slate 语言 / 已读 | `#2E6C99` | `#8FC2EC` | `#8FC2EC` |
| rose 失败 / 删除 | `#B8435A` | `#F08A9C` | `#F08A9C` |
| error | `#C0362C` | `#F06A5E` | `#F06A5E` |
| track 进度轨道 | `#E8E1D3` | `#2C2722` | `#26221E` |
| barFill 进度填充 | `#C9411A → #F0764A` | `#FF6B45 → #FFA07F` | 同墨 |
| cardShadow | `0 1px 2px rgba(25,22,18,.05)` | 无（仅发丝描边） | 无 |
| scrim 遮罩 | `rgba(20,17,12,.45)` | `rgba(4,3,2,.64)` | `rgba(0,0,0,.72)` |

**夜 Night（阅读器专用）**：背景 `#0A0908`、surface `#161311`、text `#F3EFE6`、primary `#FF6B45`；玻璃浮层 `rgba(22,19,16,.58)` + `1px rgba(255,255,255,.10)`。

- **分类原色（10 类，保持旧版不变）**：DOUJINSHI `#F44336`、MANGA `#FF9800`、ARTIST CG `#FBC02D`、GAME CG `#4CAF50`、WESTERN `#8BC34A`、NON-H `#2196F3`、IMAGE SET `#3F51B5`、COSPLAY `#9C27B0`、ASIAN PORN `#9575CD`、MISC `#F06292`；本地导入 `#4CAF50`。
- **用色纪律**：朱砂 = 主操作 / 选中 / 进度 / 当前导航；松绿 = 已下载；梅紫 = 收藏；蓝灰 = 语言 / 已读；玫红 = 失败 / 删除；琥珀 = 仅评分星；分类章 = 分类原色。**渐变只用于进度条**，其余一律纯色。

## 2. 字体与字阶

| 角色 | 字体栈（CSS / Compose） | 字号 / 行高 | 字重 | 用途 |
| --- | --- | --- | --- | --- |
| Display | `Noto Serif SC` / `Source Han Serif SC` / `Songti SC` / `SimSun`；Compose `FontFamily.Serif` | 34 / 42（平板 28 / 36） | 700 | 页面大标题（画廊、下载、收藏…） |
| Title | 同上 | 24 / 32（手机 21 / 28） | 700 | 详情 Hero 标题 |
| Section | 同上 | 18 / 26 | 700 | 区块标题、弹层 / 对话框标题 |
| CardTitle | `Noto Sans SC` / 系统黑体 | 15 / 22 | 600 | 卡片标题（2 行截断） |
| Body | 同上 | 14 / 21 | 400 | 正文、说明、设置副标题 12 / 17 |
| Label | 同上 | 13.5 / 18 | 600 | 按钮、动作行、标签名 |
| Meta | 同上 | 12 / 17 | 400 | 作者、评论者、时间副行 |
| Kicker | `Source Code Pro` / `Consolas` / `Roboto Mono` | 10 / 14，字距 1.5，大写 | 600 | 眉题（`EHVIEWER · FOLIO NO.12`），前置 6px 朱砂方点 |
| Mono | 同上，`tabular-nums` | 11 / 16 | 500 | 计数、速度、时间、页码 |
| Tag | 黑体 | 10.5 / 14 | 600 | 语义点标签（已下载 / 已收藏 / 语言） |
| Micro | 黑体 | 8.5 / 11，字距 0.5 | 700 | 分类章（`DOUJINSHI`） |

规则：时间统一带年份 `2026-12-21 22:10`；数字全部等宽；长标题列表 2 行截断、详情 3 行；空值不占位。

## 3. 形状 / 间距 / 描边 / 触控

- 圆角：`4` 分类章 · `6` 小标签 / 药丸内块 · `10` 小封面 · `12` 封面 / 输入框 / 图标底 · `14` 卡片 · `20` 居中弹窗 · `24` 底部弹层 · `999` 药丸按钮 / chip。
- 间距：`4 · 8 · 12 · 16 · 20 · 24 · 32`；页面边距 手机 **20** / 平板 **28**；网格间距 手机 `18×14` / 平板 `20×16`；卡片内边距 `11–14`。
- 描边：**1dp 发丝描边 + 色阶**（深色 / 纯黑）或 **1dp + 极轻投影**（浅色）替代重阴影。
- 触控：图标按钮 38–40dp、按钮高 42dp、最小触控 40dp、推荐 48dp。
- 封面规则：**封面永远无遮挡**；分类章 / 语义标签 / 星级放在封面下方信息区；3:4 比例，圆角 12，1px 发丝内描边。

## 4. 组件清单与 Compose 映射

| 组件 | 规范 | Compose 落点 |
| --- | --- | --- |
| 主题 | 三套 ColorScheme + Typography + Shapes（+ 夜主题用于阅读器） | `ui/nova/theme/NovaTheme.kt`、`NovaTokens.kt`；标题类 `FontFamily.Serif` |
| 顶栏 | Kicker + 宋体大标题（34 / 28）；右侧 38dp 无底圆形图标 | `FolioTopBar` / `NovaPageTopBar` 演进 |
| 频道 tab | 下划线文字 tab（13.5sp，选中加粗 + 朱砂 2dp 下划线），支持等宽计数 | `FolioTabs` |
| 搜索框 / 筛选 | 42dp 高、12dp 圆角、发丝描边；筛选按钮带朱砂计数徽标 | `FolioSearchField` / 复用旧搜索面板 |
| 画廊卡（网格） | 3:4 封面 + 标题 2 行 + `作者 · 页数` + 5 星（11px）+ 分类章 + 语义点标签 | `FolioGalleryCard`（01 / 05 共用） |
| 画廊卡（横排） | 封面 68×91 + 分类章 / 日期等宽 + 标题 + 5 星 + 标签（平板列表栏） | 同上 `layout = list` |
| 分类章 | 16dp 高、4dp 圆角、分类原色、白字 8.5sp 700 + 1px 字影；4 汉字内英文缩写 | `FolioCategoryStamp` |
| 语义点标签 | 5px 圆点 + 10.5sp 600 文字（松绿 / 梅紫 / 蓝灰 / 玫红） | `FolioMetaDot` |
| 5 星评分 | 每颗星支持按分值部分填充，颜色 `star`；列表不显示数值 | `FolioRatingStars` |
| 按钮 | 药丸：朱砂主按钮 / 墨线 tonal / 墨底 ink / 42dp 圆形图标按钮 | `FolioButton` / `NovaPillButton` 演进 |
| 药丸 chip | 30dp 高墨线药丸；选中 = 墨底反白（浅色） | `FolioPill` |
| 进度条 | 3–4dp 细线，轨道 `track`，填充朱砂渐变 | `FolioProgressBar` |
| 底部导航 | 62dp 高 5 项；选中 = 墨色 + 朱砂 2dp 顶线 | `NavigationSuiteScaffold` 的 navigationBar 项 |
| 导航 Rail | 88dp 宽；Logo `E.` + 7 主入口 + 设置 + 头像；选中 = 色块 + 朱砂左标 3dp | 同上 navigationRail 项 |
| FAB | 52dp 朱砂圆形（仅 Compact 显示） | `FolioFab` |
| 底部弹层 | 24dp 顶部圆角 + 36×4 手柄 + 发丝分隔行 | `ModalBottomSheet`（Compact / Medium） |
| 居中对话框 | 20dp 圆角、最大宽 480、宋体标题 18、药丸按钮（Expanded） | `AlertDialog` 定制 / `FolioDialog` |
| 选择 Dock | 墨底 18dp 圆角浮层：已选摘要 + 六格动作（开始 / 暂停 / 删除 / 移动 / 随机 / 排序） | `FolioSelectionDock`（Compact）；Expanded 改顶栏上下文条 |
| 设置行 | 32dp 图标底 + 标题 / 说明 + 等宽值 + 细箭头；发丝分隔；分段 / 细线滑条 / 40×24 开关 | `FolioSettingRow` |
| 阅读器玻璃浮层 | 顶部圆形 + 玻璃胶囊（标题 + 页码）；底部玻璃卡（滑条 + 工具） | `FolioReaderHud`（GL 渲染层不动） |
| 空态 / 错误 | 线性图标 + 文案 + 墨线药丸重试 | `NovaEmptyState` / `NovaErrorState` 换 token |

## 5. 响应式适配规则（手机 + 平板）

**断点**（WindowSizeClass）：Compact `<600dp` · Medium `600–839dp` · Expanded `≥840dp`。

| 维度 | Compact（手机） | Medium（小平板 / 折叠展开） | Expanded（平板） |
| --- | --- | --- | --- |
| 导航 | 底部导航 5 项（画廊 / 订阅 / 收藏 / 下载 / 更多） | NavigationRail 88dp | Rail 88dp 常驻全量入口（画廊 / 订阅 / 热门 / 排行 / 收藏 / 历史 / 下载 + 设置 + 头像） |
| 画廊 | 单栏 2 列网格；点击 push 详情 | Rail + 单栏 3–4 列（内容最大宽 840 居中） | **Rail + 列表主栏 404dp + 详情副栏**（ListDetailPaneScaffold），选中左卡即时切换右栏 |
| 详情 | 单栏内联分区（标签 / 简介 / 预览 / 评论） | 单栏，内容最大宽 840 | 双栏内联：主列 1.45fr / 侧列 1fr（信息卡 / 上传者 / 更多操作） |
| 下载 | 单栏列表；选择模式底部 Dock + FAB | Rail + 单栏 | **Rail + 队列列表 + 任务详情**（进度大数字 / 页预览 8 列 / 标签 / 任务信息） |
| 收藏 / 历史 | Library 三 tab；收藏 2 列网格；历史日期分组 | Rail + 3–4 列 | Rail + 4–6 列网格（`Adaptive(176.dp)`）；历史内容最大宽 840 |
| 设置 | 单栏分组列表（底部导航「更多」进入） | Rail + 单栏 | **Rail + 分类列表 336dp + 内容 620dp**（canonical 双栏） |
| 阅读器 | 单页 + 顶部胶囊 / 底部玻璃卡 + 设置弹层 | Rail 隐藏，单页或双页 | **双页对开（Folio Spread）**：两页 2:3、560dp 高、2dp 中缝；底部居中玻璃条（缩略带 + 滑条 + 工具） |
| 弹层 | 底部弹层 | 底部弹层 | 居中对话框（≤480dp）或侧栏；选择 Dock → 顶栏上下文操作条 |

**通用规则**
- 网格：`LazyVerticalGrid(GridCells.Adaptive(minSize = 176.dp))`；详情 / 历史 / 表单类内容限制最大宽（840 / 620），避免大屏无限拉伸。
- 导航切换：`NavigationSuiteScaffold` 在底部导航 ↔ Rail 间共享指示器动画；手机不再使用隐藏式左侧抽屉 + 头图。
- 目录映射（旧左抽屉 8 入口）：画廊 / 订阅 / 收藏 / 下载 = 底部导航 4 项；热门 / 排行榜 / 历史 / 设置 = 「更多」与「收藏（Library）」页 tab；平板 Rail 全量展开。
- Edge-to-edge：状态栏透明、内容延伸到边；底部导航 / Rail / HUD 按 `WindowInsets` 留白；与阶段 6 的 targetSdk 36 同步验收。
- 预测返回：Compact / Medium push 路由生效；Expanded 双栏下返回退出详情选中而非退出页面。

## 6. 与 Ink & Jade v1 的差异对照

| 维度 | Ink & Jade v1 | Folio v2 |
| --- | --- | --- |
| 主色 | 青玉 `#5EEAD4 / #0F8A7E` | 朱砂 `#FF6B45 / #D9481F` |
| 底色 | 冷灰蓝 `#0B0E13` / 冷白 `#F6F7F9` | 暖墨 `#12100E` / 暖纸 `#F5F1E8` |
| 标题字体 | 全黑体大标题 | 宋体（衬线）标题 + 等宽眉题 / 数字 |
| 列表形态 | 22dp 圆角横向卡片（92×124 封面） | 封面优先 3:4 网格卡 + 5 星 + 分类章 |
| 导航 | 隐藏左抽屉 + FAB 主导航 | 底部导航 5 项 ↔ NavigationRail（不再有左抽屉） |
| 平板 | 无适配（纯手机单栏） | 全量响应式：Rail / 双栏主从 / 双页阅读 / 居中弹窗 |
| 颜色体系 | 多色标签（青 / 紫 / 蓝 / 玫红 soft 底） | 单强调色 + 语义点标签（小圆点 + 文字） |
| 圆角 / 阴影 | 22–28 大圆角、卡片阴影 | 12–14 克制圆角、发丝描边、阴影极轻 |

## 7. 落地切片建议（确认原型后再实施）

> 迁移计划强调"不长期挂重构分支"：本原型分支 `design/responsive-redesign` 只承载设计稿与规范；落地应在 `main` 上按切片滚动提交、可逐片回滚。

1. **S1 Token 底座**：`NovaColors` 三套换 Folio 色值、`NovaTypography` 标题切 `FontFamily.Serif` + 新字阶、`NovaShapes` 降圆角；`NovaTokensTest` 对照 `tokens.json` 防漂移。
2. **S2 公共组件**：`FolioGalleryCard`、`FolioTabs`、`FolioPill`、`FolioMetaDot`、`FolioCategoryStamp`、`FolioRatingStars`、`FolioSelectionDock`、`FolioSettingRow`、`FolioReaderHud`。
3. **S3 自适应导航壳**：接入 `material3-adaptive` / `window-size-class`，`NavigationSuiteScaffold` 替换底部导航与左抽屉，「更多」页承载热门 / 排行 / 设置等次级入口。
4. **S4 画廊列表**：卡片换封面优先网格 + `Adaptive(176dp)` 列数；搜索 / 筛选 / 长按菜单弹层沿用旧逻辑只换皮肤。
5. **S5 画廊详情**：手机内联分区；Expanded 接入 `ListDetailPaneScaffold` 实现主从联动。
6. **S6 阅读器**：HUD 换玻璃浮层（GLView 不动）；Expanded 双页对开作为独立开关，性能不达标回退单页居中；阅读设置弹层换分段 / 细线滑条。
7. **S7 下载 / 收藏 / 历史**：下载换选择 Dock 与任务详情双栏；Library 三 tab + 网格。
8. **S8 设置**：设置行换 `FolioSettingRow`；Expanded 采用 canonical 双栏；其余 4 个设置子页自动继承。
9. **S9 收尾**：弹层策略（Compact 底部弹层 ↔ Expanded 居中对话框）、edge-to-edge（配合 targetSdk 36）、逐屏截图回归。

**风险与取舍**
- 宋体标题在低版本设备依赖系统 Serif CJK 字体（Noto Serif CJK 一般可用）；若缺失回退到系统默认并保留字重差。
- 双页阅读增加预加载页数（×2），需复用页缓存；以 S6 真机帧率 / 内存验收为准。
- 不改动 `domain` / `data` / ViewModel / 下载队列 / SpiderQueen；仅 `ui/nova/theme`、`ui/nova/components` 与各屏 Compose 宿主。

## 8. 验收清单（旧版元素核对）

- **画廊列表**：搜索面板（分类格 / 单选复选 / 高级 / 图片搜索 / 帮助）、筛选与计数、4 频道切换、跳页 / 日期跳转、长按菜单（复制 / 阅读 / 下载 / 收藏）、加载更多 / 失败重试 / 空态、书签与订阅抽屉入口。
- **画廊详情**：阅读 / 下载 / 收藏 / 评分 / 分享 / 更多、信息 / 评论 / 预览子页与跳页、Torrent / 归档（费用与标签对话框）/ 屏蔽上传者 / 新版本 / 全屏封面、评论点赞 / 投票 / 编辑。
- **阅读器**：点击分区、翻页手势与音量键、长按页面菜单、原图保存层、首次引导、GL 兜底、全部阅读设置项。
- **下载**：筛选 / 排序 / 搜索 / 重命名、批量开始 / 暂停 / 删除 / 移动 / 随机、拖拽排序、标签管理（增删改移）、本地与归档导入、打开画廊详情、分页栏。
- **收藏 / 历史**：收藏夹抽屉与新建 / 重命名、云端分页加载更多、多选移动 / 删除、历史清空、搜索栏与建议、跳页 / 日期对话框。
- **设置 / 首启 / 登录**：全部设置项分组与默认值、账号条进入登录 / Cookie / WebView 登录、首启同意 / 统计 / 站点选择 / 安全锁。
