<div align="center">

# Emaki

**从零实现的 Android 原生 E-Hentai / ExHentai 画廊客户端**
Kotlin · Jetpack Compose · 单 Activity · 手机 / 平板全响应式

[![License](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-API%2026%2B-3DDC84.svg)](#构建与运行)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF.svg)](gradle/libs.versions.toml)
![Version](https://img.shields.io/badge/version-1.0.0-c8471a.svg)

</div>

## 简介

Emaki 是一个从零实现的 Android 原生画廊客户端（Kotlin + Jetpack Compose，单 Activity、手机 / 平板全响应式），视觉与信息架构对齐 **Folio 设计系统**（画廊杂志 / 编辑风），覆盖 **E-Hentai / ExHentai** 站点的浏览、搜索、阅读、下载与资料库能力。

> **当前状态**：**1.0.0 正式版（General Availability）** 已发布——M0–M8 全部 39 / 39 切片完成，M9「1.0 正式版加固」7 / 7 切片完成；签名 APK 与校验和随 GitHub Release 发布。

## 功能特性

- **浏览与搜索**：画廊首页 / 订阅 / 热门 / 排行频道、Paging 3 分页、搜索与筛选（分类、标签、页数、评分）、搜索历史与建议、本地结果排序、上传者屏蔽
- **画廊详情与社区**：封面、标签云、预览子页、评论（读 / 写 / 编辑 / 投票）、评分、收藏夹、归档请求、Torrent、分享与深链
- **账号与会话**：WebView 官方登录 + Cookie 捕获，Cookie 经 AndroidKeyStore AES-256-GCM 加密存储；支持手动 Cookie 导入、E-Hentai / ExHentai 站点切换、会话探活与诊断
- **阅读器**：手机单页 / 平板双页对开（Folio Spread）、手势与缩放仲裁、玻璃 HUD、目录 / 亮度 / 阅读设置、GIF 动图、自动翻页、缩略图、书签与已读进度、离线阅读
- **下载中心**：前台下载服务与队列恢复、有界并发与退避重试、任务详情 / 标签 / 排序 / 搜索、站点归档与 zip / CBZ 导入、离线阅读衔接
- **资料库**：收藏夹同步与多选管理、历史、书签、标签订阅（My Tags）与更新流、热门、排行榜
- **设置与数据**：外观 / 阅读 / 下载 / 站点与网络 / 账号 / 高级 / 关于；完整备份与恢复、缓存与孤儿清理、SAF 存储迁移、诊断包导出
- **设计与体验**：Folio 三主题（Paper / Ink / Black）+ 阅读器 Night；Compact / Medium / Expanded 自适应与左抽屉导航；200% 字体、TalkBack 语义、三语（简体中文 / English / 繁體中文）与 RTL
- **工程质量**：Konsist 架构守卫、Roborazzi 截图回归（基线共 288 张）、Lint 阻断、R8、基准测试与 CI / 发布流水线

## 界面预览

| 画廊列表 | 阅读器 | Folio 设计系统 |
| --- | --- | --- |
| ![画廊列表](design/design-preview-nova/01-gallery-list/png/board.png) | ![阅读器](design/design-preview-nova/03-reader/png/board.png) | ![设计系统](design/design-preview-nova/00-design-system/png/board.png) |

> 设计板源自仓库内 Folio 原型快照（[design/design-preview-nova](design/design-preview-nova/README.md)）；应用界面截图基线（Roborazzi，基线共 288 张）位于 [app/src/test/screenshots](app/src/test/screenshots/README.md)。

## 技术栈

| 领域 | 选型 |
| --- | --- |
| 语言 / UI | Kotlin 2.2.10 · Jetpack Compose（BOM 2026.06.01）· Material 3 Adaptive · Navigation 3 |
| 架构 | 模块化单体 · 单向数据流 · MVVM（`UI → ViewModel → UseCase → Repository → DataSource`）· Hilt 2.57.2 |
| 数据 | Room 2.8.5（schema 导出与迁移测试）· DataStore 1.2.1 · Paging 3 · kotlinx.serialization |
| 网络 / 解析 | OkHttp 5 · jsoup 1.24.1 纯 JVM 解析器（fixture 黄金测试）· Coil 3 |
| 测试 / 质量 | JUnit 4 · Robolectric · Roborazzi 截图回归 · Konsist 架构守卫 · Lint（`abortOnError`）|
| 构建 | JDK 21 · Gradle 9.6.0 · AGP 9.5.3 · KSP · R8 · GitHub Actions |
| SDK | `compileSdk` / `targetSdk` 36 · `minSdk` 26 |

所有依赖与插件版本集中在 [gradle/libs.versions.toml](gradle/libs.versions.toml)。

## 工程结构

```text
Emaki/
├── app/                  # 入口：Application / MainActivity（Hilt）、首启门禁与根导航壳、Biometric 安全锁、根 DI
├── build-logic/          # 约定插件：Android Application / Library / Feature / Compose / Hilt / KSP / JVM
├── core/
│   ├── common/           # 纯 Kotlin 公共内核（AppResult / AppError / Clock …）
│   ├── designsystem/     # Folio Token、三主题、字阶 / 形状 / 图标 / 组件
│   ├── network/          # OkHttp 工厂、Cookie 加密、DoH、图片 HTTP 客户端
│   ├── parser/           # 纯 JVM 解析器、URL Builder、DTO（黄金测试）
│   ├── database/         # Room 实体 / DAO / schema / 迁移
│   ├── preferences/      # DataStore 封装与类型化设置
│   └── testing/          # 测试规则与 Fake
├── domain/               # 纯 Kotlin 领域模型与仓储 / 管线接口
├── data/                 # 仓储实现、Mapper、缓存策略
├── download/             # 前台下载服务、DownloadEngine、队列与恢复
├── feature/              # gallery / onboarding / account / library / reader / downloads / settings
├── design/               # Folio 原型快照（只读）与 tokens.json 基准
├── docs/plan/            # 开发计划总览
└── tools/                # 发布校验、冒烟 / 升级自动化与依赖审计脚本
```

模块边界与依赖方向由 Konsist 架构规则（`app/src/test/kotlin/com/emaki/app/architecture/`）守护。

## 构建与运行

环境要求：**JDK 21**、**Android SDK platform 36**（`local.properties` 或 `ANDROID_HOME`）；首次构建需访问 Google Maven / Maven Central。

```bash
# 构建 debug APK
./gradlew :app:assembleDebug

# 全模块单元测试（含 TokensParityTest、Konsist 架构规则、Hilt/Robolectric 注入）
./gradlew testDebugUnitTest :domain:test :core:common:test :core:parser:test

# Roborazzi 截图回归（基线在 app/src/test/screenshots/）
./gradlew :app:verifyRoborazziDebug

# 全模块 Lint
./gradlew lintDebug

# 发布构建（配置签名后产出已签名 app-release.apk，否则 unsigned）
./gradlew :app:assembleRelease
```

## 文档

| 文档 | 内容 |
| --- | --- |
| [docs/plan/README.md](docs/plan/README.md) | 开发计划总览：里程碑、完成情况、范围边界与立项口径 |
| [design/design-preview-nova/README.md](design/design-preview-nova/README.md) | Folio 原型快照（设计板 / 规范 / 来源说明） |
| [design/folio/tokens.json](design/folio/tokens.json) | 设计 token 基准（颜色 / 字阶 / 形状 / 断点） |
| [app/src/test/screenshots/README.md](app/src/test/screenshots/README.md) | Roborazzi 截图基线的生成环境、校验命令与更新约定 |

## 发布与分发

- 版本单一来源为 [version.properties](version.properties)（`versionName` / `versionCode`，公式：`MAJOR*1_000_000 + MINOR*1_000 + PATCH*10 + (RC N 或正式版 9)`）
- 推送 `v*` tag 触发 [.github/workflows/release.yml](.github/workflows/release.yml)：全量门禁 → 签名构建 → `apksigner verify` / 校验和 → GitHub Release（APK 直接分发，不产出 AAB，Release Notes 自动生成）
- 签名密钥不入库：CI 使用仓库 Secrets `EMAKI_RELEASE_KEYSTORE_BASE64`、`EMAKI_RELEASE_KEYSTORE_PASSWORD`、`EMAKI_RELEASE_KEY_ALIAS`、`EMAKI_RELEASE_KEY_PASSWORD`；本地使用被 `.gitignore` 忽略的 `keystore.properties` 或同名环境变量
- 日常 CI 见 [.github/workflows/ci.yml](.github/workflows/ci.yml)：`assembleDebug`、全模块单测（含 Konsist）、`lintDebug` 与定时模拟器仪器测试

## 设计系统

视觉与布局以 [design/design-preview-nova/00-design-system/README.md](design/design-preview-nova/00-design-system/README.md) 与 [design/folio/tokens.json](design/folio/tokens.json) 为准；Kotlin 常量位于 `core/designsystem/.../theme/`，由 `TokensParityTest` 逐项对账防止设计与实现漂移。原型快照于 2026-12-23 以只读方式导入本仓库，来源与核对约定见 [design/design-preview-nova/SOURCE.md](design/design-preview-nova/SOURCE.md)。

## 已知限制与免责声明

- 已知限制、后续计划与问题反馈将通过 GitHub Issues / Releases 跟踪
- 本项目为第三方非官方客户端，与 E-Hentai / ExHentai 及其运营方无任何关联，未获其认可或授权
- 仓库不包含任何账号凭据或站点内容；站点访问与内容使用请遵守所在地区法律法规及站点条款，由使用者自行承担责任

## 致谢

- [xiaojieonly/Ehviewer_CN_SXJ](https://github.com/xiaojieonly/Ehviewer_CN_SXJ)：Emaki 的立项思路与功能对照来源于此项目
- [seven332/EhViewer](https://github.com/seven332/EhViewer) 及社区各分支的维护者与贡献者
