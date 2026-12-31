package com.emaki.feature.downloads

import android.app.Application
import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeDownloadArchiveImporter
import com.emaki.core.testing.FakeDownloadController
import com.emaki.core.testing.FakeDownloadRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.download.DownloadPage
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadStorageNaming
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.gallery.GalleryCategory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class DownloadsRouteTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun task(
        id: Long,
        status: DownloadTaskStatus,
        title: String = "Gallery $id",
        labelId: Long = 1L,
        pageCount: Int = 10,
        createdAt: Long = id,
    ) = DownloadTask(
        id = id,
        gid = id,
        token = "tok-$id",
        title = title,
        category = GalleryCategory.MANGA,
        pageCount = pageCount,
        labelId = labelId,
        status = status,
        createdAt = createdAt,
        updatedAt = createdAt,
    )

    private fun setRoute(
        tasks: List<DownloadTask>,
        labels: List<DownloadLabel> = listOf(DownloadLabel(1L, "默认", isDefault = true)),
        pages: Map<Long, List<DownloadPage>> = emptyMap(),
        compact: Boolean = true,
        expanded: Boolean = false,
        onOpenGallery: (Long, String, String) -> Unit = { _, _, _ -> },
        onOpenReader: (Long, String, String, Int?) -> Unit = { _, _, _, _ -> },
        fileActions: DownloadFileActions? = null,
        importer: FakeDownloadArchiveImporter = FakeDownloadArchiveImporter(),
    ): Pair<FakeDownloadRepository, FakeDownloadController> {
        val repo = FakeDownloadRepository().apply {
            tasksFlow.value = tasks
            labelsFlow.value = labels
            pagesFlow.value = pages
        }
        val controller = FakeDownloadController()
        val viewModel = DownloadsViewModel(repo, controller, importer)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                DownloadsRoute(
                    viewModel = viewModel,
                    onOpenGallery = onOpenGallery,
                    compact = compact,
                    expanded = expanded,
                    onOpenReader = onOpenReader,
                    fileActions = fileActions,
                )
            }
        }
        composeRule.waitForIdle()
        return repo to controller
    }

    @Test
    fun tabsLabelsSearchAndSortSheetFilterVisibleTasks() {
        val labels = listOf(
            DownloadLabel(1L, "默认", isDefault = true),
            DownloadLabel(2L, "画集", isDefault = false),
        )
        setRoute(
            tasks = listOf(
                task(1, DownloadTaskStatus.DOWNLOADING, title = "月下的图书馆"),
                task(2, DownloadTaskStatus.COMPLETED, title = "夏日的信", labelId = 2L),
                task(3, DownloadTaskStatus.FAILED, title = "深海回声"),
            ),
            labels = labels,
        )

        composeRule.onNodeWithTag("download_card_1").assertExists()
        composeRule.onNodeWithTag("download_card_2").assertExists()
        composeRule.onNodeWithTag("download_card_3").assertExists()

        composeRule.onNodeWithTag("downloads_tab_completed").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_card_2").assertExists()
        composeRule.onNodeWithTag("download_card_1").assertDoesNotExist()

        composeRule.onNodeWithTag("downloads_tab_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_label_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_card_2").assertExists()
        composeRule.onNodeWithTag("download_card_1").assertDoesNotExist()
        composeRule.onNodeWithTag("download_card_3").assertDoesNotExist()

        composeRule.onNodeWithTag("download_label_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_search_input").performTextInput("深海")
        composeRule.onNodeWithTag("downloads_search_input").performImeAction()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_card_3").assertExists()
        composeRule.onNodeWithTag("download_card_1").assertDoesNotExist()
        composeRule.onNodeWithTag("downloads_search_clear").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_card_1").assertExists()

        composeRule.onNodeWithTag("downloads_sort").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_sort_sheet").assertExists()
        composeRule.onNodeWithTag("download_sort_title").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_sort_sheet").assertDoesNotExist()
    }

    @Test
    fun cardActionButtonsToggleTasksAndSelectionDockRunsBatchActions() {
        val (_, controller) = setRoute(
            tasks = listOf(
                task(1, DownloadTaskStatus.DOWNLOADING, title = "任务一"),
                task(2, DownloadTaskStatus.PAUSED, title = "任务二"),
                task(3, DownloadTaskStatus.QUEUED, title = "任务三"),
            ),
        )

        composeRule.onNodeWithTag("download_action_1").performClick()
        composeRule.onNodeWithTag("download_action_2").performClick()
        composeRule.onNodeWithTag("download_action_3").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(1L), controller.pauseCalls)
        assertEquals(listOf(2L), controller.resumeCalls)
        assertEquals(1, controller.startCalls)
        composeRule.onNodeWithTag("downloads_detail_pane").assertDoesNotExist()
        composeRule.onNodeWithTag("downloads_list").assertExists()

        composeRule.onNodeWithTag("download_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_selection_dock").assertExists()
        composeRule.onAllNodesWithText("已选 1 项").assertCountEquals(2)

        composeRule.onNodeWithTag("download_card_2").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("已选 2 项").assertCountEquals(2)

        composeRule.onNodeWithTag("downloads_selection_pause").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(1L, 1L), controller.pauseCalls)
        composeRule.onNodeWithTag("downloads_selection_dock").assertDoesNotExist()
        composeRule.onNodeWithText("已暂停 1 项任务").assertExists()

        composeRule.onNodeWithTag("download_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_selection_delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_delete_dialog").assertExists()
        composeRule.onNodeWithTag("downloads_delete_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_delete_dialog").assertDoesNotExist()

        composeRule.onNodeWithTag("downloads_selection_delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_delete_confirm").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(listOf(1L)), controller.deleteCalls)
        composeRule.onNodeWithText("已删除 1 项任务及其文件").assertExists()
    }

    @Test
    fun compactCompletedTaskOpensDetailAndBackReturnsToList() {
        val readerOpens = mutableListOf<Triple<Long, String, String>>()
        val (_, controller) = setRoute(
            tasks = listOf(
                task(1, DownloadTaskStatus.DOWNLOADING, title = "任务一"),
                task(2, DownloadTaskStatus.COMPLETED, title = "已下载的画廊", pageCount = 2),
            ),
            pages = mapOf(
                2L to listOf(
                    DownloadPage(
                        id = 20L,
                        taskId = 2L,
                        pageIndex = 0,
                        status = DownloadPageStatus.DONE,
                        filePath = "/tmp/task_2/page_0001.jpg",
                    ),
                    DownloadPage(
                        id = 21L,
                        taskId = 2L,
                        pageIndex = 1,
                        status = DownloadPageStatus.DONE,
                        filePath = "/tmp/task_2/page_0002.jpg",
                    ),
                ),
            ),
            onOpenReader = { gid, token, title, _ -> readerOpens += Triple(gid, token, title) },
        )

        composeRule.onNodeWithTag("downloads_list").assertExists()
        composeRule.onNodeWithTag("downloads_detail_pane").assertDoesNotExist()

        composeRule.onNodeWithTag("download_card_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_detail_pane").assertExists()
        composeRule.onNodeWithTag("downloads_detail_title").assertTextEquals("已下载的画廊")
        composeRule.onNodeWithTag("downloads_list").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_pages_count").assertTextEquals("已下载 2 / 2 页")
        val labelChip = composeRule.onNodeWithTag("detail_label_chip").fetchSemanticsNode().boundsInRoot
        val infoCard = composeRule.onNodeWithTag("detail_task_info").fetchSemanticsNode().boundsInRoot
        val pagesGrid = composeRule.onNodeWithTag("detail_pages_grid").fetchSemanticsNode().boundsInRoot
        assertTrue("labels should sit above task info", labelChip.bottom <= infoCard.top)
        assertTrue("task info should sit above downloaded pages", infoCard.bottom <= pagesGrid.top)
        composeRule.onNodeWithTag("detail_action_read").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(Triple(2L, "tok-2", "已下载的画廊")), readerOpens)
        assertTrue(controller.pauseCalls.isEmpty())

        composeRule.onNodeWithTag("downloads_detail_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_detail_pane").assertDoesNotExist()
        composeRule.onNodeWithTag("download_card_2").assertExists()
    }

    @Test
    fun compactDetailStorageActionDoesNotShowPathAndOpensFullPathDialog() {
        setRoute(
            tasks = listOf(task(3, DownloadTaskStatus.COMPLETED, title = "无页任务", pageCount = 2)),
        )

        composeRule.onNodeWithTag("download_card_3").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_info_storage").assertTextEquals("查看路径")
        composeRule.onAllNodesWithText("应用私有目录", substring = true).assertCountEquals(0)
        composeRule.onNodeWithTag("detail_info_storage").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_full_path_dialog").assertExists()
        composeRule.onNodeWithTag("detail_full_path_value")
            .assertTextContains(DownloadStorageNaming.folderName(3L), substring = true)
    }

    @Test
    fun compactDetailFullPathDialogCopiesFullPath() {
        setRoute(
            tasks = listOf(task(3, DownloadTaskStatus.COMPLETED, title = "无页任务", pageCount = 2)),
        )

        composeRule.onNodeWithTag("download_card_3").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_info_storage").performClick()
        composeRule.waitForIdle()
        val shownPath = composeRule.onNodeWithTag("detail_full_path_value")
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .joinToString("") { it.text }
        assertTrue(shownPath.contains(DownloadStorageNaming.folderName(3L)))
        composeRule.onNodeWithTag("detail_full_path_copy").performClick()
        composeRule.waitForIdle()
        val clipboard = ApplicationProvider.getApplicationContext<Application>()
            .getSystemService(ClipboardManager::class.java)
        assertEquals(shownPath, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        composeRule.onNodeWithTag("detail_full_path_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_full_path_dialog").assertDoesNotExist()
    }

    @Test
    fun compactDetailPlacesIconActionsInCenteredRowWithEvenSpacing() {
        setRoute(
            tasks = listOf(task(2, DownloadTaskStatus.COMPLETED, title = "已下载的画廊", pageCount = 2)),
        )

        composeRule.onNodeWithTag("download_card_2").performClick()
        composeRule.waitForIdle()
        val pane = composeRule.onNodeWithTag("downloads_detail_pane").fetchSemanticsNode().boundsInRoot
        val read = composeRule.onNodeWithTag("detail_action_read").fetchSemanticsNode().boundsInRoot
        val bounds = listOf(
            "detail_action_directory",
            "detail_action_share",
            "detail_action_rename",
            "detail_action_open_gallery",
            "detail_action_delete",
        ).map { tag -> composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot }

        bounds.forEach { action ->
            assertTrue("icon actions should sit below the primary actions", action.top >= read.bottom - 1f)
            assertTrue("icon actions should stay inside the pane", action.left >= pane.left && action.right <= pane.right)
        }
        val gaps = bounds.zipWithNext { left, right -> right.left - left.right }
        gaps.forEach { gap -> assertEquals(gaps.first(), gap, 2f) }
        val rowCenter = (bounds.first().left + bounds.last().right) / 2f
        assertEquals(pane.center.x, rowCenter, 2f)
    }

    @Test
    fun compactDetailSystemBackReturnsToList() {
        setRoute(
            tasks = listOf(task(2, DownloadTaskStatus.COMPLETED, title = "已下载的画廊", pageCount = 2)),
        )

        composeRule.onNodeWithTag("download_card_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_detail_pane").assertExists()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_detail_pane").assertDoesNotExist()
        composeRule.onNodeWithTag("download_card_2").assertExists()
    }

    @Test
    fun compactActiveTaskRowOpensDetailAndDetailToggleControlsDownload() {
        val (_, controller) = setRoute(
            tasks = listOf(task(1, DownloadTaskStatus.DOWNLOADING, title = "任务一")),
        )

        composeRule.onNodeWithTag("download_card_1").performClick()
        composeRule.waitForIdle()
        assertTrue(controller.pauseCalls.isEmpty())
        composeRule.onNodeWithTag("downloads_detail_pane").assertExists()
        composeRule.onNodeWithTag("downloads_list").assertDoesNotExist()

        composeRule.onNodeWithTag("detail_action_toggle").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(1L), controller.pauseCalls)
        composeRule.onNodeWithTag("downloads_detail_pane").assertExists()
    }

    @Test
    fun labelManagerCreatesLabelAndMoreSheetRenamesTaskAndOpensGallery() {
        val opened = mutableListOf<Triple<Long, String, String>>()
        val (repo, _) = setRoute(
            tasks = listOf(task(1, DownloadTaskStatus.DOWNLOADING, title = "月下的图书馆")),
            onOpenGallery = { gid, token, title -> opened += Triple(gid, token, title) },
        )

        composeRule.onNodeWithTag("downloads_labels_manage").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("label_manager").assertExists()
        composeRule.onNodeWithTag("label_create_open").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("label_name_input").performTextInput("收藏")
        composeRule.onNodeWithTag("label_editor_confirm").performClick()
        composeRule.waitForIdle()
        assertTrue(repo.labelsFlow.value.any { it.name == "收藏" })
        composeRule.onNodeWithTag("label_manager_done").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("label_manager").assertDoesNotExist()
        composeRule.onNodeWithText("已新建标签「收藏」").assertExists()

        composeRule.onNodeWithTag("downloads_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_more_sheet").assertExists()
        composeRule.onNodeWithTag("download_more_rename").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("task_rename_dialog").assertExists()
        composeRule.onNodeWithTag("task_rename_input").performTextReplacement("新标题")
        composeRule.onNodeWithTag("task_rename_confirm").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(1L to "新标题"), repo.taskRenameRequests)
        composeRule.onNodeWithText("任务已重命名为「新标题」").assertExists()

        composeRule.onNodeWithTag("downloads_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_more_open_gallery").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(Triple(1L, "tok-1", "新标题")), opened)
    }

    @Test
    fun reorderOverlayDragAndConfirmPersistQueueOrder() {
        val (repo, _) = setRoute(
            tasks = listOf(
                task(10, DownloadTaskStatus.QUEUED, title = "排队一"),
                task(11, DownloadTaskStatus.QUEUED, title = "排队二"),
                task(12, DownloadTaskStatus.QUEUED, title = "排队三"),
            ),
        )

        composeRule.onNodeWithTag("downloads_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_more_reorder").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_reorder_dialog").assertExists()
        composeRule.onNodeWithTag("reorder_row_10").assertExists()

        composeRule.onNodeWithTag("reorder_handle_10").performTouchInput {
            down(center)
            moveBy(Offset(0f, 80f))
            moveBy(Offset(0f, 80f))
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reorder_confirm").performClick()
        composeRule.waitForIdle()

        assertEquals(setOf(10L, 11L, 12L), repo.reorderRequests.last().toSet())
        assertTrue(repo.reorderRequests.last() != listOf(10L, 11L, 12L))
        composeRule.onNodeWithText("已保存队列排序").assertExists()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedDetailPlacesIconActionsInOwnCenteredRow() {
        setRoute(
            tasks = listOf(task(2, DownloadTaskStatus.COMPLETED, title = "已下载的画廊", pageCount = 2)),
            compact = false,
            expanded = true,
        )

        val pane = composeRule.onNodeWithTag("downloads_detail_pane").fetchSemanticsNode().boundsInRoot
        val read = composeRule.onNodeWithTag("detail_action_read").fetchSemanticsNode().boundsInRoot
        val bounds = listOf(
            "detail_action_directory",
            "detail_action_share",
            "detail_action_rename",
            "detail_action_open_gallery",
            "detail_action_delete",
        ).map { tag -> composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot }
        bounds.forEach { action ->
            assertTrue("icon actions should sit below the primary actions", action.top >= read.bottom - 1f)
            assertTrue("icon actions should stay inside the pane", action.left >= pane.left && action.right <= pane.right)
        }
        val gaps = bounds.zipWithNext { left, right -> right.left - left.right }
        gaps.forEach { gap -> assertEquals(gaps.first(), gap, 2f) }
        val rowCenter = (bounds.first().left + bounds.last().right) / 2f
        assertEquals(pane.center.x, rowCenter, 2f)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedLayoutShowsDetailPaneAndSelectionBar() {
        val opened = mutableListOf<Triple<Long, String, String>>()
        setRoute(
            tasks = listOf(
                task(1, DownloadTaskStatus.DOWNLOADING, title = "月下的图书馆", createdAt = 3L),
                task(2, DownloadTaskStatus.COMPLETED, title = "夏日的信"),
            ),
            compact = false,
            expanded = true,
            onOpenGallery = { gid, token, title -> opened += Triple(gid, token, title) },
        )

        composeRule.onNodeWithTag("downloads_detail_pane").assertExists()
        composeRule.onNodeWithTag("detail_action_rename").assertExists()
        composeRule.onNodeWithTag("detail_action_toggle").assertExists()
        composeRule.onNodeWithTag("detail_action_open_gallery").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(Triple(1L, "tok-1", "月下的图书馆")), opened)

        composeRule.onNodeWithTag("download_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_selection_bar").assertExists()
        composeRule.onNodeWithTag("download_card_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("已选 2 项").assertExists()

        composeRule.onNodeWithTag("selection_bar_exit").assertExists()
        composeRule.onNodeWithTag("detail_action_open_gallery").assertExists()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedDetailShowsPageGridTaskInfoAndRetriesFailedPage() {
        val pages = listOf(
            DownloadPage(
                id = 10L,
                taskId = 1L,
                pageIndex = 0,
                status = DownloadPageStatus.DONE,
                filePath = "/tmp/a.jpg",
                sizeBytes = 100L,
            ),
            DownloadPage(
                id = 11L,
                taskId = 1L,
                pageIndex = 1,
                status = DownloadPageStatus.FAILED,
                errorMessage = "error_http",
            ),
            DownloadPage(id = 12L, taskId = 1L, pageIndex = 2, status = DownloadPageStatus.DOWNLOADING),
            DownloadPage(id = 13L, taskId = 1L, pageIndex = 3, status = DownloadPageStatus.PENDING),
        )
        val (_, controller) = setRoute(
            tasks = listOf(
                task(1, DownloadTaskStatus.DOWNLOADING, title = "月下的图书馆", pageCount = 4).copy(
                    uploader = "aoi",
                    createdAt = 1_000L,
                    updatedAt = 1_000L,
                ),
            ),
            pages = mapOf(1L to pages),
            compact = false,
            expanded = true,
        )

        composeRule.onNodeWithTag("detail_pages_grid").assertExists()
        composeRule.onNodeWithTag("detail_page_0").assertExists()
        composeRule.onNodeWithTag("detail_page_1").assertExists()
        composeRule.onNodeWithTag("detail_page_2").assertExists()
        composeRule.onNodeWithTag("detail_page_3").assertExists()
        composeRule.onNodeWithTag("detail_pages_count").assertTextEquals("已下载 1 / 4 页")
        composeRule.onNodeWithTag("detail_task_info").assertExists()
        composeRule.onNodeWithTag("detail_info_status").assertExists()
        composeRule.onNodeWithTag("detail_info_pages").assertTextEquals("1 / 4")
        composeRule.onNodeWithTag("detail_info_speed").assertExists()
        composeRule.onNodeWithTag("detail_info_elapsed").assertExists()
        composeRule.onNodeWithTag("detail_info_storage").assertExists()
        composeRule.onNodeWithTag("detail_info_added").assertExists()
        composeRule.onNodeWithTag("detail_offline_hint").assertExists()
        composeRule.onNodeWithTag("detail_action_stop").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_action_read").assertIsEnabled()

        composeRule.onNodeWithTag("detail_page_1").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(1L to 1), controller.retryPageCalls)
        composeRule.onNodeWithText("已重试第 2 页").assertExists()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedDetailShowsJapaneseTitleInlineMetaUploadedTimeAndSmallDelete() {
        setRoute(
            tasks = listOf(
                task(1, DownloadTaskStatus.DOWNLOADING, title = "月下的图书馆", pageCount = 4).copy(
                    titleJpn = "月下の図書館",
                    uploader = "aoi",
                    postedAt = "2026-12-21 22:10",
                ),
            ),
            compact = false,
            expanded = true,
        )

        composeRule.onNodeWithTag("downloads_detail_title_jpn").assertTextEquals("月下の図書館")
        composeRule.onNodeWithTag("downloads_detail_meta_line").assertExists()
        composeRule.onNodeWithTag("downloads_detail_uploader").assertTextEquals("@aoi")
        composeRule.onNodeWithTag("downloads_detail_pages").assertTextEquals("4 页")
        composeRule.onNodeWithTag("downloads_detail_label_name").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_label_chip").assertExists()
        composeRule.onNodeWithTag("downloads_detail_posted_at").assertTextEquals("2026-12-21 22:10")
        val metaLine = composeRule.onNodeWithTag("downloads_detail_meta_line")
            .fetchSemanticsNode().boundsInRoot
        val postedAt = composeRule.onNodeWithTag("downloads_detail_posted_at")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("posted time should sit on its own line below the meta line", postedAt.top >= metaLine.bottom - 1f)
        composeRule.onNodeWithTag("detail_info_posted").assertTextEquals("2026-12-21 22:10")
        composeRule.onNodeWithTag("detail_action_rename").assertExists()
        composeRule.onNodeWithTag("detail_action_delete").assertExists()
        // The delete action is a small icon next to rename rather than a large pill button.
        composeRule.onNodeWithTag("detail_action_delete").assertExists()
        val galleryAction = composeRule.onNodeWithTag("detail_action_open_gallery")
            .fetchSemanticsNode().boundsInRoot
        val deleteAction = composeRule.onNodeWithTag("detail_action_delete")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("gallery action should sit left of delete", galleryAction.right <= deleteAction.left)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedDetailHeaderPlacesTitleBelowKickerRightOfBackButton() {
        setRoute(
            tasks = listOf(
                task(1, DownloadTaskStatus.DOWNLOADING, title = "月下的图书馆", pageCount = 4),
            ),
            compact = false,
            expanded = true,
        )

        val back = composeRule.onNodeWithTag("downloads_detail_back").fetchSemanticsNode().boundsInRoot
        val title = composeRule.onNodeWithTag("downloads_detail_title").fetchSemanticsNode().boundsInRoot
        val kicker = composeRule.onNodeWithText("DOWNLOAD · DETAIL").fetchSemanticsNode().boundsInRoot
        assertTrue("title should sit right of the back button", title.left >= back.right)
        assertTrue("title should sit below the page-type kicker", title.top >= kicker.bottom - 1f)

        composeRule.onNodeWithTag("downloads_detail_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_detail_empty").assertExists()
        composeRule.onNodeWithTag("downloads_detail_title").assertDoesNotExist()

        composeRule.onNodeWithTag("download_card_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_detail_title").assertTextEquals("月下的图书馆")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedDetailReadStopAndSingleTaskDeleteFlow() {
        val opened = mutableListOf<Triple<Long, String, String>>()
        val startPages = mutableListOf<Int?>()
        val (_, controller) = setRoute(
            tasks = listOf(
                task(1, DownloadTaskStatus.DOWNLOADING, title = "月下的图书馆", pageCount = 4),
            ),
            pages = mapOf(
                1L to listOf(
                    DownloadPage(
                        id = 10L,
                        taskId = 1L,
                        pageIndex = 0,
                        status = DownloadPageStatus.DONE,
                        filePath = "/tmp/task_1/page_0001.jpg",
                    ),
                ),
            ),
            compact = false,
            expanded = true,
            onOpenReader = { gid, token, title, startPage ->
                opened += Triple(gid, token, title)
                startPages += startPage
            },
        )

        composeRule.onNodeWithTag("detail_action_read").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(Triple(1L, "tok-1", "月下的图书馆")), opened)
        assertEquals(listOf<Int?>(null), startPages)

        composeRule.onNodeWithTag("detail_action_delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_single_delete_dialog").assertExists()
        composeRule.onNodeWithTag("downloads_single_delete_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_single_delete_dialog").assertDoesNotExist()
        assertTrue(controller.deleteCalls.isEmpty())

        composeRule.onNodeWithTag("detail_action_delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_single_delete_confirm").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(listOf(1L)), controller.deleteCalls)
        composeRule.onNodeWithText("已删除 1 项任务及其文件").assertExists()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedDetailPageThumbnailOpensReaderAtThatPage() {
        val opened = mutableListOf<Triple<Long, String, String>>()
        val startPages = mutableListOf<Int?>()
        val (_, controller) = setRoute(
            tasks = listOf(
                task(1, DownloadTaskStatus.DOWNLOADING, title = "月下的图书馆", pageCount = 3),
            ),
            pages = mapOf(
                1L to listOf(
                    DownloadPage(
                        id = 10L,
                        taskId = 1L,
                        pageIndex = 0,
                        status = DownloadPageStatus.DONE,
                        filePath = "/tmp/task_1/page_0001.jpg",
                    ),
                    DownloadPage(
                        id = 11L,
                        taskId = 1L,
                        pageIndex = 1,
                        status = DownloadPageStatus.FAILED,
                        errorMessage = "error_http",
                    ),
                    DownloadPage(
                        id = 12L,
                        taskId = 1L,
                        pageIndex = 2,
                        status = DownloadPageStatus.DONE,
                        filePath = "/tmp/task_1/page_0003.jpg",
                    ),
                ),
            ),
            compact = false,
            expanded = true,
            onOpenReader = { gid, token, title, startPage ->
                opened += Triple(gid, token, title)
                startPages += startPage
            },
        )

        composeRule.onNodeWithTag("detail_page_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_page_0").performClick()
        composeRule.waitForIdle()
        assertEquals(
            listOf(
                Triple(1L, "tok-1", "月下的图书馆"),
                Triple(1L, "tok-1", "月下的图书馆"),
            ),
            opened,
        )
        assertEquals(listOf<Int?>(3, 1), startPages)

        composeRule.onNodeWithTag("detail_page_1").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(1L to 1), controller.retryPageCalls)
        assertEquals(2, opened.size)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedDetailReadIsDisabledWithoutDownloadedPages() {
        setRoute(
            tasks = listOf(task(1, DownloadTaskStatus.QUEUED, title = "排队任务", pageCount = 4)),
            compact = false,
            expanded = true,
        )
        composeRule.onNodeWithTag("detail_action_read").assertIsNotEnabled()
        composeRule.onNodeWithTag("detail_offline_hint").assertExists()
        composeRule.onNodeWithTag("detail_action_stop").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedDetailSharesPagesAndFallsBackWhenDirectoryUnavailable() {
        val calls = mutableListOf<String>()
        var directoryResult = DownloadFileActionResult.UNAVAILABLE
        var shareResult = DownloadFileActionResult.SHARED
        val fileActions = object : DownloadFileActions {
            override fun openDirectory(
                task: DownloadTask,
                pageFiles: List<String>,
            ): DownloadFileActionResult {
                calls += "open:${task.id}:${pageFiles.joinToString(",")}"
                return directoryResult
            }

            override fun shareFiles(
                task: DownloadTask,
                pageFiles: List<String>,
            ): DownloadFileActionResult {
                calls += "share:${task.id}:${pageFiles.joinToString(",")}"
                return shareResult
            }
        }
        setRoute(
            tasks = listOf(
                task(1, DownloadTaskStatus.COMPLETED, title = "已完成任务", pageCount = 2).copy(
                    saveDir = null,
                ),
            ),
            pages = mapOf(
                1L to listOf(
                    DownloadPage(
                        id = 10L,
                        taskId = 1L,
                        pageIndex = 0,
                        status = DownloadPageStatus.DONE,
                        filePath = "/tmp/task_1/page_0001.jpg",
                    ),
                    DownloadPage(
                        id = 11L,
                        taskId = 1L,
                        pageIndex = 1,
                        status = DownloadPageStatus.DONE,
                        filePath = "/tmp/task_1/page_0002.jpg",
                    ),
                ),
            ),
            compact = false,
            expanded = true,
            fileActions = fileActions,
        )

        composeRule.onNodeWithTag("detail_action_share").performClick()
        composeRule.waitForIdle()
        assertEquals(
            listOf("share:1:/tmp/task_1/page_0001.jpg,/tmp/task_1/page_0002.jpg"),
            calls,
        )
        composeRule.onNodeWithText("已分享 2 个页面文件").assertExists()

        composeRule.onNodeWithTag("detail_action_directory").performClick()
        composeRule.waitForIdle()
        assertEquals(
            "open:1:/tmp/task_1/page_0001.jpg,/tmp/task_1/page_0002.jpg",
            calls.last(),
        )
        composeRule.onNodeWithText("保存位置：/tmp/task_1").assertExists()

        composeRule.onNodeWithTag("downloads_notice_dismiss").performClick()
        composeRule.waitForIdle()
        directoryResult = DownloadFileActionResult.OPENED
        shareResult = DownloadFileActionResult.UNAVAILABLE
        composeRule.onNodeWithTag("detail_action_directory").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_notice").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_action_share").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("没有可分享的页面文件").assertExists()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedDetailShowsCompletedTaskMetricsStorageAndTimestamp() {
        val completed = task(3, DownloadTaskStatus.COMPLETED, title = "夏日的信", pageCount = 2).copy(
            uploader = "momo",
            createdAt = 1_765_900_000_000L,
            updatedAt = 1_765_960_000_000L,
            completedAt = 1_765_960_000_000L,
            saveDir = "/files/downloads/task_3",
        )
        setRoute(
            tasks = listOf(completed),
            pages = mapOf(
                3L to listOf(
                    DownloadPage(
                        id = 30L,
                        taskId = 3L,
                        pageIndex = 0,
                        status = DownloadPageStatus.DONE,
                        filePath = "/files/downloads/task_3/page_0001.jpg",
                        sizeBytes = 5_000_000L,
                    ),
                    DownloadPage(
                        id = 31L,
                        taskId = 3L,
                        pageIndex = 1,
                        status = DownloadPageStatus.DONE,
                        filePath = "/files/downloads/task_3/page_0002.jpg",
                        sizeBytes = 5_000_000L,
                    ),
                ),
            ),
            compact = false,
            expanded = true,
        )

        composeRule.onNodeWithTag("detail_info_status").assertTextEquals("已完成")
        composeRule.onNodeWithTag("detail_info_pages").assertTextEquals("2 / 2")
        composeRule.onNodeWithTag("detail_info_elapsed").assertTextEquals("16:40:00")
        composeRule.onNodeWithTag("detail_info_speed").assertTextEquals("166 B/s")
        composeRule.onNodeWithTag("detail_info_storage").assertTextEquals("查看路径")
        composeRule.onNodeWithTag("detail_info_storage").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_full_path_value").assertTextEquals("/files/downloads/task_3")
        composeRule.onNodeWithTag("detail_full_path_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_info_added").assertExists()
        composeRule.onNodeWithTag("detail_offline_hint").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_action_read").assertIsEnabled()
        composeRule.onNodeWithTag("detail_action_stop").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_action_delete").assertExists()
        composeRule.onNodeWithTag("detail_page_0").assertExists()
        composeRule.onNodeWithTag("detail_page_1").assertExists()
    }

    @Test
    fun moreSheetIncludesImportRowAndClosesWhenClicked() {
        setRoute(tasks = listOf(task(1, DownloadTaskStatus.COMPLETED)))
        composeRule.onNodeWithTag("downloads_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_more_sheet").assertExists()
        composeRule.onNodeWithTag("download_more_import").assertExists()
        composeRule.onNodeWithTag("download_more_import").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_more_sheet").assertDoesNotExist()
    }

    @Test
    fun detailLabelsEditorAllowsMultiSelectAndPersists() {
        val labels = listOf(
            DownloadLabel(1L, "默认", isDefault = true),
            DownloadLabel(2L, "画集", isDefault = false),
            DownloadLabel(3L, "收藏", isDefault = false),
        )
        val (repo, _) = setRoute(
            tasks = listOf(task(1, DownloadTaskStatus.COMPLETED, title = "多标签画廊", pageCount = 2)),
            labels = labels,
        )
        composeRule.onNodeWithTag("download_card_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_labels_edit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_labels_dialog").assertExists()
        composeRule.onNodeWithTag("detail_label_option_2").performClick()
        composeRule.onNodeWithTag("detail_label_option_3").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_labels_confirm").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_labels_dialog").assertDoesNotExist()
        val updated = repo.tasksFlow.value.first { it.id == 1L }
        assertEquals(setOf(1L, 2L, 3L), updated.labelIds)
        composeRule.onNodeWithTag("detail_label_chip_1").assertExists()
        composeRule.onNodeWithTag("detail_label_chip_2").assertExists()
        composeRule.onNodeWithTag("detail_label_chip_3").assertExists()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w960dp-h600dp-xhdpi")
    fun expandedDetailPaneKeepsMoreThanHalfScreenWidth() {
        setRoute(
            tasks = listOf(task(1, DownloadTaskStatus.COMPLETED, title = "宽屏详情", pageCount = 2)),
            compact = false,
            expanded = true,
        )
        val pane = composeRule.onNodeWithTag("downloads_detail_pane").fetchSemanticsNode().boundsInRoot
        val root = composeRule.onNodeWithTag("downloads_screen").fetchSemanticsNode().boundsInRoot
        assertTrue("detail width=${pane.width} screen=${root.width}", pane.width > root.width / 2f)
    }
}
