# Parser 测试夹具来源

本目录的 HTML 夹具用于 `:core:parser` 的纯 JVM 黄金测试。部分夹具导入自上游 EhViewer 系开源实现（GPL-3.0）的测试资源，属于 GPL-3.0 兼容素材，归属与许可遵循根目录 `LICENSE`（O-03 / D-02）。
所有夹具均为只读测试数据，不包含真实账号 Cookie 或个人信息；仅用于解析结构回归。

## 导入自上游开源实现（2026-12-23 复制）

| Emaki 夹具 | 上游来源文件名（`app/src/test/resources/com/hippo/ehviewer/client/parser/`） | 页面类型 |
| --- | --- | --- |
| `gallery_list_e_minimal.html` | `GalleryListParserTestEMinimal.html` | E-Hentai 画廊列表（`table.itg gltm` 极简表格布局，25 条，含翻页 `ptt`） |
| `gallery_list_e_thumbnail.html` | `GalleryListParserTestEThumbnail.html` | E-Hentai 画廊列表（`div.itg gld` 缩略图网格，25 条） |
| `gallery_list_e_extended.html` | `GalleryListParserTestEExtended.html` | E-Hentai 画廊列表（`table.itg glte` 扩展布局，含上传者/标签/评分，25 条） |
| `gallery_list_search_new.html` | `GalleryListParserNew3.html` | ExHentai 搜索/新版列表（`itg gltc`，含 `.searchtext` 结果数、JS `prevurl/nexturl` 翻页，25 条） |
| `gallery_list_empty.html` | `EmptyGalleryList.html` | 空结果列表（`No unfiltered results in this page range.`） |
| `gallery_detail.html` | `GalleryDetail.html` | ExHentai 画廊详情（gid 3101249，28 条评论含投票/编辑，`gt200` 预览，42 个预览页） |
| `gallery_detail_new.html` | `GalleryDetailNew.html` | E-Hentai 新版画廊详情（gid 4391411，20 项雪碧图预览，无评论） |
| `gallery_preview_multipage.html` | `newPage.html` | 画廊预览多页页面（gid 2217617，`gdtm` 40 项，`ptt` 共 10 个预览页，评论区含 `click to show all`） |
| `gallery_preview_single.html` | `spiderInfo.html` | ExHentai 画廊预览单页（gid 2564406，`gdtm` 8 项，`ptt` 仅 1 页） |
| `favorites_list.html` | `FavoritesListParser.html` | E-Hentai 收藏夹（10 个收藏夹计数 67/9/0…/2，选中夹 0，Favorited 排序，`itg glte` 50 条，游标翻页 `next/prev`） |
| `toplist_overview.html` | `GalleryTopList.html` | E-Hentai 排行榜总览（7 类 × 4 时间范围共 28 个榜单，各 10 项） |
| `toplist_galleries.html` | `TopListGallary.html` | 排行榜详情页（`toplist.php?tl=15` Galleries Yesterday，`gltc` 50 条，`ptt` 200 页） |
| `popular.html` | `GalleryTopListEX.html` | ExHentai 热门页（`popular`，`gltc` 紧凑布局 50 条，无翻页） |
| `uconfig_page.html` | `EhUconfig.html` | 站点设置页 `uconfig.php`（20 个设置分区，radio/select/checkbox/text/textarea） |
| `archive_download_eh.html` | `ArchiveDownloadDialogEh.html` | 归档下载页（原始/重采样 + H@H 5 档，GP/Credits 余额） |
| `archive_download_ex.html` | `ArchiveDownloadDialogEx.html` | ExHentai 归档下载页（无余额段落，1920x/2560x 为 N/A 禁用项） |
| `torrent_list_multi.html` | `torrentList.html` | 画廊 Torrent 列表（2 条，含发布时间/大小/做种/下载/上传者/链接） |
| `torrent_list_single.html` | `torrentList1.html` | 画廊 Torrent 列表（1 条，链接路径含个人化片段，解析不读取或保存 Cookie） |

> E1-05 未导入上游 `MyTagList.html`：该夹具包含真实账号 `apiuid`/`apikey`，改为 clean-room 合成 `my_tags.html`（占位 `apiuid=1000`/`apikey=test-api-key-0000`）与 `my_tags_empty.html`。

## Emaki 合成夹具（clean-room，2026-12-23）

按站点已知 HTML 结构手写，用于覆盖上游夹具未包含的边界分支，不复制上游业务源码。

| 夹具 | 覆盖场景 |
| --- | --- |
| `gallery_list_ads_pinned.html` | 广告行（无画廊链接，跳过）、置顶行（`isPinned=true`）、普通行、结果数文本、最后一页翻页（无 `nextUrl`） |
| `gallery_detail_unavailable.html` | 受限/失效详情页（`pining for the fjords` → `GALLERY_UNAVAILABLE`） |
| `restricted_login.html` | 需要登录（`You must be logged in`） |
| `restricted_captcha.html` | 验证码/人机校验（`You must prove you are human`） |
| `comments_features.html` | 评论投票可用/已投、Edit 按钮、得分、投票明细、最后编辑时间、上传者评论、`click to show all` 分页提示 |
| `gallery_preview_large.html` | 旧版大图预览（`gdtl`）与预览翻页 |
| `favorites_empty.html` | 空收藏夹（10 个计数为 0 的收藏夹、选中夹 0、Favorited 排序、空列表提示但不含下一页） |
| `favorites_login_required.html` | 收藏夹未登录页（`This page requires you to log on.` → `LOGIN_REQUIRED`） |
| `watched_no_tags.html` | 订阅/Watched 页无订阅标签提示（`You do not have any watched tags`，`hasWatchedTags=false`） |
| `watched_list.html` | 订阅/Watched 页画廊列表（2 条、`gltc` 布局、`ptt` 2 页） |
| `my_tags.html` | 用户标签页（1 个 Tagset、3 个标签：watched / hidden / 普通、权重 10/-5/0、颜色与占位 API 凭据） |
| `my_tags_empty.html` | 用户标签空列表（仅新增行 `usertag_0` 与 Tagset） |
| `archive_ready.html` | 归档就绪页（`Click Here To Start Downloading` 链接） |
| `archive_request_queued.html` | 归档请求排队/处理中页（`currently being archived` → `Queued`，E7-03 合成） |
| `archive_request_insufficient_gp.html` | 归档请求积分不足页（`not enough GP` → `InsufficientFunds`，E7-03 合成） |
| `archive_request_link_expired.html` | 归档下载链接过期页（`download link has expired` → `LinkExpired`，E7-03 合成） |
| `search_suggestions.json` | `tagsuggest` 响应（对象形 `tags`、含重复项与无命名空间标签） |
| `search_suggestions_error.json` | `tagsuggest` 错误响应（`error` 字段） |
| `quick_search_presets.json` | 旧版快速搜索数组导出（2 条，含 -1 哨兵值） |
| `quick_search_backup.json` | 备份包装格式（`quickSearches` 数组、字符串数字、缺失/空白名称条目） |
| `history_snapshot.json` | 历史快照 JSON（2 条有效 + 1 条无效 gid、readPage 超出 totalPages 夹紧、站点文本/枚举名类别） |
| `comment_vote.json` | 评论投票响应 JSON（`comment_id`/`comment_score`/`comment_vote`） |
| `editable_comment.json` | 可编辑评论响应 JSON（`editable_comment` 内嵌 `commenttext_edit` textarea） |
| `comment_submit_error.html` | 评论提交错误页（`#chd` 相邻 `<p>` 错误文案，登录失效场景） |
| `showpage_image.html` | 阅读 showpage 加载页（`#img` 图片地址、`showkey`、`nl()` skip-hath key、`#i7` 原图 `fullimg` 链接、页码 `10 / 11`、图片尺寸与文件信息） |
| `showpage_loading.html` | 阅读 showpage 未就绪页（无 `#img`，仅 `loadfail`/`nl()` 加载提示 → `Loading`） |
| `showpage_quota.html` | 阅读 showpage 配额占位页（`509.gif` 占位图 → `QuotaExceeded`） |
| `archive_request_preparing.html` | 归档请求定位页（`Locating archive server and preparing file for download...` + `#continue` 跳转链接 → `Preparing(pollUrl)`，E9-02 真实站点校准合成，脱敏主机与令牌） |
| `archive_request_hath_unavailable.html` | H@H 归档被拒页（`You must have a H@H client assigned to your account to use this feature.` → `HathUnavailable`，E9-02 真实站点校准合成） |
| `archive_ready_relative.html` | 归档服务器就绪页（`Click Here To Start Downloading` 相对下载链接，E9-02 真实站点校准合成） |
