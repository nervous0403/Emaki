package com.emaki.feature.downloads

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeDownloadArchiveImporter
import com.emaki.core.testing.FakeDownloadController
import com.emaki.core.testing.FakeDownloadRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.download.DownloadPage
import com.emaki.domain.download.DownloadPageEvent
import com.emaki.domain.download.DownloadPageRejection
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadPageUpdate
import com.emaki.domain.download.DownloadQueueRules
import com.emaki.domain.download.DownloadRejectionReason
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskStatus
import java.io.ByteArrayInputStream
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class DownloadsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private fun task(
        id: Long,
        status: DownloadTaskStatus,
        title: String = "Gallery $id",
        labelId: Long = 1L,
        pageCount: Int = 4,
        tags: List<String> = emptyList(),
        uploader: String? = null,
        createdAt: Long = id,
    ) = DownloadTask(
        id = id,
        gid = id,
        token = "tok-$id",
        title = title,
        category = GalleryCategory.MANGA,
        uploader = uploader,
        tags = tags,
        pageCount = pageCount,
        labelId = labelId,
        status = status,
        createdAt = createdAt,
        updatedAt = createdAt,
    )

    private fun donePages(taskId: Long, count: Int, bytesEach: Long = 100L): List<DownloadPage> =
        (0 until count).map { index ->
            DownloadPage(
                id = taskId * 100 + index,
                taskId = taskId,
                pageIndex = index,
                status = DownloadPageStatus.DONE,
                sizeBytes = bytesEach,
                filePath = "/tmp/$taskId-$index.jpg",
            )
        }

    private fun repoWith(
        tasks: List<DownloadTask>,
        labels: List<DownloadLabel> = listOf(DownloadLabel(1L, "默认", isDefault = true)),
        pages: Map<Long, List<DownloadPage>> = emptyMap(),
    ) = FakeDownloadRepository().apply {
        tasksFlow.value = tasks
        labelsFlow.value = labels
        pagesFlow.value = pages
    }

    private fun createViewModel(
        repo: FakeDownloadRepository,
        controller: FakeDownloadController = FakeDownloadController(),
        importer: FakeDownloadArchiveImporter = FakeDownloadArchiveImporter(),
    ): DownloadsViewModel = DownloadsViewModel(repo, controller, importer).also { it.random = Random(7) }

    private fun DownloadsViewModel.select(vararg taskIds: Long) {
        enterSelectionMode()
        val byId = uiState.value.tasks.associateBy { it.id }
        taskIds.forEach { id -> byId[id]?.let(::onTaskClick) }
    }

    @Test
    fun observesTasksAndBuildsFilteredEntries() = runTest(dispatcher.scheduler) {
        val labels = listOf(
            DownloadLabel(1L, "默认", isDefault = true),
            DownloadLabel(2L, "画集", isDefault = false),
        )
        val repo = repoWith(
            tasks = listOf(
                task(1, DownloadTaskStatus.DOWNLOADING, title = "月下的图书馆", uploader = "aoi"),
                task(2, DownloadTaskStatus.COMPLETED, title = "夏日的信", labelId = 2L, createdAt = 5L),
                task(3, DownloadTaskStatus.FAILED, title = "深海回声", tags = listOf("artist:umi")),
                task(4, DownloadTaskStatus.QUEUED, title = "雨后的城市与猫", uploader = "kaze"),
            ),
            labels = labels,
            pages = mapOf(
                1L to donePages(1, 2, bytesEach = 500L),
                2L to donePages(2, 4, bytesEach = 250L),
            ),
        )
        val vm = createViewModel(repo)
        val state = vm.uiState.value
        assertEquals(DownloadSort.NEWEST, state.sort)
        assertEquals(listOf(2L, 4L, 3L, 1L), state.entries.map { it.task.id })
        assertEquals(4, state.tabCounts[DownloadStatusTab.ALL])
        assertEquals(2, state.tabCounts[DownloadStatusTab.ACTIVE])
        assertEquals(1, state.tabCounts[DownloadStatusTab.COMPLETED])
        assertEquals(1, state.tabCounts[DownloadStatusTab.FAILED])
        assertEquals(2, state.activeCount)
        assertEquals(1, state.completedCount)
        assertEquals(2_000L, state.usedBytes)
        assertEquals(3, state.labelCounts[1L])
        assertEquals(1, state.labelCounts[2L])
        assertEquals(2, state.progress[1L]!!.donePages)

        vm.selectTab(DownloadStatusTab.COMPLETED)
        assertEquals(listOf(2L), vm.uiState.value.entries.map { it.task.id })
        vm.selectTab(DownloadStatusTab.ALL)
        vm.selectLabel(2L)
        assertEquals(listOf(2L), vm.uiState.value.entries.map { it.task.id })
        vm.selectLabel(null)
        vm.onKeywordChange("kaze")
        vm.submitSearch()
        assertEquals(listOf(4L), vm.uiState.value.entries.map { it.task.id })
        vm.clearSearch()
        vm.onKeywordChange("artist:umi")
        vm.submitSearch()
        assertEquals(listOf(3L), vm.uiState.value.entries.map { it.task.id })
        vm.clearSearch()

        vm.selectSort(DownloadSort.TITLE)
        assertEquals(
            listOf("夏日的信", "月下的图书馆", "深海回声", "雨后的城市与猫"),
            vm.uiState.value.entries.map { it.task.title },
        )
        vm.selectSort(DownloadSort.NEWEST)
        assertEquals(listOf(2L, 4L, 3L, 1L), vm.uiState.value.entries.map { it.task.id })
        vm.selectSort(DownloadSort.SIZE)
        assertEquals(listOf(2L, 1L, 4L, 3L), vm.uiState.value.entries.map { it.task.id })

        repo.tasksFlow.value = repo.tasksFlow.value + task(5, DownloadTaskStatus.CANCELED)
        assertEquals(5, vm.uiState.value.tabCounts[DownloadStatusTab.ALL])
        assertEquals(2, vm.uiState.value.tabCounts[DownloadStatusTab.FAILED])
    }

    @Test
    fun taskActionClicksToggleControllerAndRowClickOpensDetailBeforeLongPressSelection() = runTest(dispatcher.scheduler) {
        val controller = FakeDownloadController()
        val repo = repoWith(
            tasks = listOf(
                task(1, DownloadTaskStatus.DOWNLOADING),
                task(2, DownloadTaskStatus.PAUSED),
                task(3, DownloadTaskStatus.FAILED),
                task(4, DownloadTaskStatus.QUEUED),
                task(5, DownloadTaskStatus.COMPLETED),
            ),
        )
        val vm = createViewModel(repo, controller)
        val tasks = vm.uiState.value.tasks.associateBy { it.id }

        vm.onTaskActionClick(tasks.getValue(1))
        vm.onTaskActionClick(tasks.getValue(2))
        vm.onTaskActionClick(tasks.getValue(3))
        vm.onTaskActionClick(tasks.getValue(4))
        vm.onTaskActionClick(tasks.getValue(5))
        advanceUntilIdle()

        assertEquals(listOf(1L), controller.pauseCalls)
        assertEquals(listOf(2L), controller.resumeCalls)
        assertEquals(listOf(3L), controller.retryCalls)
        assertEquals(1, controller.startCalls)
        assertNull(vm.uiState.value.focusedTaskId)
        assertFalse(vm.uiState.value.detailOpen)

        vm.onTaskClick(tasks.getValue(5))
        advanceUntilIdle()
        assertEquals(5L, vm.uiState.value.focusedTaskId)
        assertTrue(vm.uiState.value.detailOpen)
        assertEquals(5L, vm.uiState.value.openedDetailEntry()?.task?.id)
        assertEquals(listOf(1L), controller.pauseCalls)

        vm.onTaskLongPress(tasks.getValue(1))
        assertTrue(vm.uiState.value.selectionMode)
        assertEquals(setOf(1L), vm.uiState.value.selectedTaskIds)
        vm.onTaskClick(tasks.getValue(2))
        assertEquals(setOf(1L, 2L), vm.uiState.value.selectedTaskIds)
        assertTrue(controller.resumeCalls.size == 1)
        vm.onTaskLongPress(tasks.getValue(2))
        assertEquals(setOf(1L), vm.uiState.value.selectedTaskIds)
        vm.clearSelection()
        assertFalse(vm.uiState.value.selectionMode)
        assertTrue(vm.uiState.value.selectedTaskIds.isEmpty())

        vm.enterSelectionMode()
        assertTrue(vm.uiState.value.selectionMode)
        vm.selectAll()
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L), vm.uiState.value.selectedTaskIds)
        assertTrue(vm.uiState.value.allSelected)
        vm.exitSelection()
        assertFalse(vm.uiState.value.selectionMode)
    }

    @Test
    fun rowClickOpensDetailForActiveTaskWithoutControllingAndActionClickControlsWithoutOpening() = runTest(dispatcher.scheduler) {
        val controller = FakeDownloadController()
        val vm = createViewModel(
            repoWith(
                tasks = listOf(
                    task(1, DownloadTaskStatus.DOWNLOADING),
                    task(2, DownloadTaskStatus.COMPLETED),
                ),
            ),
            controller,
        )
        val tasks = vm.uiState.value.tasks.associateBy { it.id }

        vm.onTaskClick(tasks.getValue(1))
        assertTrue(vm.uiState.value.detailOpen)
        assertEquals(1L, vm.uiState.value.openedDetailEntry()?.task?.id)
        assertTrue(controller.pauseCalls.isEmpty())

        vm.closeDetail()
        assertFalse(vm.uiState.value.detailOpen)
        assertNull(vm.uiState.value.openedDetailEntry())

        vm.onTaskActionClick(tasks.getValue(1))
        advanceUntilIdle()
        assertEquals(listOf(1L), controller.pauseCalls)
        assertFalse(vm.uiState.value.detailOpen)
        assertNull(vm.uiState.value.openedDetailEntry())

        vm.onTaskClick(tasks.getValue(2))
        assertTrue(vm.uiState.value.detailOpen)
        assertEquals(2L, vm.uiState.value.openedDetailEntry()?.task?.id)
        vm.onTaskLongPress(tasks.getValue(2))
        assertEquals(setOf(2L), vm.uiState.value.selectedTaskIds)
    }

    @Test
    fun deniedNotificationPermissionShowsActionableNotice() = runTest(dispatcher.scheduler) {
        val viewModel = createViewModel(repoWith(listOf(task(1, DownloadTaskStatus.QUEUED))))
        advanceUntilIdle()
        viewModel.onNotificationPermissionDenied()
        assertEquals(DownloadNotice.NotificationPermissionDenied, viewModel.uiState.value.notice)
        assertFalse(viewModel.uiState.value.notice!!.isError)
        viewModel.dismissNotice()
        assertNull(viewModel.uiState.value.notice)
    }

    @Test
    fun selectionModeAndSelectedIdsSurviveProcessRecreation() = runTest(dispatcher.scheduler) {
        val repo = repoWith(
            listOf(
                task(1, DownloadTaskStatus.PAUSED),
                task(2, DownloadTaskStatus.QUEUED),
                task(3, DownloadTaskStatus.COMPLETED),
            ),
        )
        val savedState = SavedStateHandle()
        val first = DownloadsViewModel(
            repo,
            FakeDownloadController(),
            FakeDownloadArchiveImporter(),
            savedStateHandle = savedState,
        )
        advanceUntilIdle()
        first.select(1, 3)
        advanceUntilIdle()
        assertTrue(first.uiState.value.selectionMode)
        assertEquals(setOf(1L, 3L), first.uiState.value.selectedTaskIds)

        val restoredHandle = SavedStateHandle(
            mapOf(
                DownloadsViewModel.KEY_SELECTION_MODE to savedState.get<Boolean>(DownloadsViewModel.KEY_SELECTION_MODE),
                DownloadsViewModel.KEY_SELECTED_TASK_IDS to
                    savedState.get<LongArray>(DownloadsViewModel.KEY_SELECTED_TASK_IDS),
            ),
        )
        val restored = DownloadsViewModel(
            repo,
            FakeDownloadController(),
            FakeDownloadArchiveImporter(),
            savedStateHandle = restoredHandle,
        )
        advanceUntilIdle()
        assertTrue(restored.uiState.value.selectionMode)
        assertEquals(setOf(1L, 3L), restored.uiState.value.selectedTaskIds)
    }

    @Test
    fun selectionBatchStartPauseShuffleAndReorderCallControllerOrRepository() = runTest(dispatcher.scheduler) {
        val controller = FakeDownloadController()
        val repo = repoWith(
            tasks = listOf(
                task(1, DownloadTaskStatus.PAUSED),
                task(2, DownloadTaskStatus.FAILED),
                task(3, DownloadTaskStatus.QUEUED),
                task(4, DownloadTaskStatus.QUEUED),
                task(5, DownloadTaskStatus.QUEUED),
            ),
        )
        val vm = createViewModel(repo, controller)
        vm.select(1L, 2L, 3L)
        vm.startSelected()
        advanceUntilIdle()
        assertEquals(listOf(1L), controller.resumeCalls)
        assertEquals(listOf(2L), controller.retryCalls)
        assertEquals(1, controller.startCalls)
        assertFalse(vm.uiState.value.selectionMode)
        assertEquals(DownloadNotice.Started(3), vm.uiState.value.notice)
        vm.dismissNotice()
        assertNull(vm.uiState.value.notice)

        repo.tasksFlow.value = listOf(
            task(1, DownloadTaskStatus.DOWNLOADING),
            task(2, DownloadTaskStatus.RESOLVING),
            task(3, DownloadTaskStatus.PAUSED),
            task(4, DownloadTaskStatus.COMPLETED),
        )
        vm.select(1L, 2L, 3L, 4L)
        vm.pauseSelected()
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L), controller.pauseCalls)
        assertEquals(DownloadNotice.Paused(2), vm.uiState.value.notice)

        val queueTasks = listOf(
            task(10, DownloadTaskStatus.QUEUED),
            task(11, DownloadTaskStatus.COMPLETED),
            task(12, DownloadTaskStatus.QUEUED),
            task(13, DownloadTaskStatus.QUEUED),
        )
        repo.tasksFlow.value = queueTasks
        val expected = DownloadQueueRules.shuffledQueued(queueTasks, Random(7))
        vm.random = Random(7)
        vm.select(10L)
        vm.shuffleQueued()
        advanceUntilIdle()
        assertEquals(expected, repo.reorderRequests.last())
        assertEquals(expected, repo.tasksFlow.value.map { it.id })
        assertEquals(DownloadNotice.Shuffled, vm.uiState.value.notice)
        assertFalse(vm.uiState.value.selectionMode)

        vm.openReorder()
        assertTrue(vm.uiState.value.reorderOpen)
        val initialIds = vm.uiState.value.reorderIds
        assertEquals(3, initialIds.size)
        assertFalse(initialIds.contains(11L))
        vm.moveReorder(0, 2)
        val movedIds = vm.uiState.value.reorderIds
        assertEquals(DownloadReorder.move(initialIds, 0, 2), movedIds)
        vm.confirmReorder()
        advanceUntilIdle()
        assertEquals(movedIds, repo.reorderRequests.last())
        assertEquals(DownloadNotice.QueueReordered, vm.uiState.value.notice)
        assertFalse(vm.uiState.value.reorderOpen)
        assertEquals(DownloadSort.QUEUE, vm.uiState.value.sort)
    }

    @Test
    fun deleteSelectionRequiresConfirmationAndPersists() = runTest(dispatcher.scheduler) {
        val controller = FakeDownloadController()
        val repo = repoWith(
            tasks = listOf(
                task(1, DownloadTaskStatus.QUEUED),
                task(2, DownloadTaskStatus.COMPLETED, labelId = 1L),
                task(3, DownloadTaskStatus.FAILED),
            ),
            labels = listOf(
                DownloadLabel(1L, "默认", isDefault = true),
                DownloadLabel(2L, "画集", isDefault = false),
            ),
        )
        val vm = createViewModel(repo, controller)
        vm.select(1L, 2L)
        vm.requestDeleteSelected()
        assertTrue(vm.uiState.value.deleteConfirmOpen)
        vm.dismissDeleteConfirm()
        assertFalse(vm.uiState.value.deleteConfirmOpen)
        vm.requestDeleteSelected()
        vm.confirmDeleteSelected()
        advanceUntilIdle()
        assertEquals(listOf(listOf(1L, 2L)), controller.deleteCalls)
        assertEquals(DownloadNotice.Deleted(2), vm.uiState.value.notice)
        assertFalse(vm.uiState.value.deleteConfirmOpen)
        assertFalse(vm.uiState.value.selectionMode)

        vm.select(1L)
        vm.requestDeleteSelected()
        controller.onDelete = { AppResult.Failure(AppError.Offline) }
        vm.confirmDeleteSelected()
        advanceUntilIdle()
        assertEquals(DownloadNotice.ActionFailed(AppError.Offline), vm.uiState.value.notice)
        assertFalse(vm.uiState.value.deleteConfirmOpen)
    }

    @Test
    fun detailLabelEditorTogglesMultipleLabelsAndFallsBackToDefault() = runTest(dispatcher.scheduler) {
        val repo = repoWith(
            tasks = listOf(task(1, DownloadTaskStatus.COMPLETED, labelId = 1L)),
            labels = listOf(
                DownloadLabel(1L, "默认", isDefault = true),
                DownloadLabel(2L, "画集", isDefault = false),
                DownloadLabel(3L, "收藏", isDefault = false),
            ),
        )
        val vm = createViewModel(repo)
        vm.openDetailLabelEditor(1L)
        assertEquals(1L, vm.uiState.value.detailLabelTaskId)
        assertEquals(setOf(1L), vm.uiState.value.detailLabelDraft)
        vm.toggleDetailLabel(1L)
        vm.toggleDetailLabel(2L)
        vm.toggleDetailLabel(3L)
        vm.confirmDetailLabels()
        advanceUntilIdle()
        val updated = repo.tasksFlow.value.first { it.id == 1L }
        assertEquals(setOf(2L, 3L), updated.labelIds)
        assertEquals(2L, updated.labelId)
        assertNull(vm.uiState.value.detailLabelTaskId)

        vm.openDetailLabelEditor(1L)
        vm.toggleDetailLabel(2L)
        vm.toggleDetailLabel(3L)
        vm.confirmDetailLabels()
        advanceUntilIdle()
        val fallback = repo.tasksFlow.value.first { it.id == 1L }
        assertEquals(setOf(1L), fallback.labelIds)
        assertEquals(1L, fallback.labelId)
    }

    @Test
    fun labelManagerCreatesRenamesReordersDeletesAndProtectsDefault() = runTest(dispatcher.scheduler) {
        val repo = repoWith(
            tasks = listOf(
                task(1, DownloadTaskStatus.QUEUED, labelId = 2L),
                task(2, DownloadTaskStatus.COMPLETED, labelId = 2L),
                task(3, DownloadTaskStatus.QUEUED, labelId = 1L),
            ),
            labels = listOf(
                DownloadLabel(1L, "默认", isDefault = true),
                DownloadLabel(2L, "画集", isDefault = false),
            ),
        )
        val vm = createViewModel(repo)
        vm.openLabelManager()
        assertTrue(vm.uiState.value.labelManagerOpen)
        vm.startCreateLabel()
        assertTrue(vm.uiState.value.labelManager.creating)
        vm.onLabelDraftChange("   ")
        vm.submitLabelEditor()
        assertEquals(LabelNameError.EMPTY, vm.uiState.value.labelManager.error)
        vm.onLabelDraftChange("a".repeat(21))
        vm.submitLabelEditor()
        assertEquals(LabelNameError.TOO_LONG, vm.uiState.value.labelManager.error)
        vm.onLabelDraftChange("画集")
        vm.submitLabelEditor()
        assertEquals(LabelNameError.DUPLICATE, vm.uiState.value.labelManager.error)
        vm.onLabelDraftChange("  fav  ")
        vm.submitLabelEditor()
        advanceUntilIdle()
        val created = repo.labelsFlow.value.last()
        assertEquals("fav", created.name)
        assertEquals(3L, created.id)
        assertEquals(DownloadNotice.LabelCreated("fav"), vm.uiState.value.notice)
        assertFalse(vm.uiState.value.labelManager.editorActive)

        vm.startRenameLabel(1L)
        assertNull(vm.uiState.value.labelManager.editingLabelId)
        vm.startRenameLabel(2L)
        assertEquals(2L, vm.uiState.value.labelManager.editingLabelId)
        vm.onLabelDraftChange("收藏")
        vm.submitLabelEditor()
        advanceUntilIdle()
        assertEquals("收藏", repo.labelsFlow.value.first { it.id == 2L }.name)
        assertEquals(DownloadNotice.LabelRenamed("收藏"), vm.uiState.value.notice)

        vm.startRenameLabel(3L)
        vm.onLabelDraftChange("收藏")
        vm.submitLabelEditor()
        assertEquals(LabelNameError.DUPLICATE, vm.uiState.value.labelManager.error)
        vm.cancelLabelEditor()
        assertFalse(vm.uiState.value.labelManager.editorActive)

        vm.moveLabelDown(2L)
        advanceUntilIdle()
        assertEquals(listOf(1L, 3L, 2L), repo.labelReorderRequests.last())
        assertEquals(listOf(1L, 3L, 2L), repo.labelsFlow.value.map { it.id })
        vm.moveLabelDown(2L)
        assertEquals(1, repo.labelReorderRequests.size)
        vm.moveLabelUp(3L)
        assertEquals(1, repo.labelReorderRequests.size)
        vm.moveLabelUp(2L)
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L, 3L), repo.labelReorderRequests.last())

        vm.requestDeleteLabel(1L)
        assertNull(vm.uiState.value.labelManager.deleteConfirmLabelId)
        vm.requestDeleteLabel(2L)
        assertEquals(2L, vm.uiState.value.labelManager.deleteConfirmLabelId)
        vm.dismissDeleteLabel()
        assertNull(vm.uiState.value.labelManager.deleteConfirmLabelId)
        vm.requestDeleteLabel(2L)
        vm.confirmDeleteLabel()
        advanceUntilIdle()
        assertEquals(listOf(2L), repo.deleteLabelRequests)
        assertEquals(listOf(1L, 3L), repo.labelsFlow.value.map { it.id })
        assertEquals(1L, repo.tasksFlow.value.first { it.id == 1L }.labelId)
        assertEquals(DownloadNotice.LabelDeleted("收藏", 2), vm.uiState.value.notice)
        assertFalse(vm.uiState.value.labelManagerOpen)

        vm.openLabelManager()
        vm.requestDeleteLabel(3L)
        repo.onDeleteLabel = { AppResult.Success(false) }
        vm.confirmDeleteLabel()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.labelManager.submitError)
        assertTrue(vm.uiState.value.labelManagerOpen)
    }

    @Test
    fun renameTaskValidatesPersistsAndSurfacesServerErrors() = runTest(dispatcher.scheduler) {
        val repo = repoWith(tasks = listOf(task(1, DownloadTaskStatus.QUEUED, title = "旧标题")))
        val vm = createViewModel(repo)
        vm.openRenameTask(1L)
        assertEquals("旧标题", vm.uiState.value.taskRename?.draft)
        vm.onTaskRenameDraftChange("   ")
        vm.submitTaskRename()
        assertEquals(TaskTitleError.EMPTY, vm.uiState.value.taskRename?.error)
        vm.onTaskRenameDraftChange("t".repeat(121))
        vm.submitTaskRename()
        assertEquals(TaskTitleError.TOO_LONG, vm.uiState.value.taskRename?.error)
        vm.onTaskRenameDraftChange("  新标题  ")
        vm.submitTaskRename()
        advanceUntilIdle()
        assertEquals(listOf(1L to "新标题"), repo.taskRenameRequests)
        assertEquals("新标题", repo.tasksFlow.value.single().title)
        assertEquals(DownloadNotice.TaskRenamed("新标题"), vm.uiState.value.notice)
        assertNull(vm.uiState.value.taskRename)

        vm.openRenameTask(1L)
        vm.onTaskRenameDraftChange("失败标题")
        repo.onRenameTask = { _, _ -> AppResult.Failure(AppError.Storage("boom")) }
        vm.submitTaskRename()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.taskRename)
        assertEquals(AppError.Storage("boom"), vm.uiState.value.taskRename?.serverError)
        assertFalse(vm.uiState.value.taskRename?.submitting == true)
        vm.dismissTaskRename()
        assertNull(vm.uiState.value.taskRename)
    }

    @Test
    fun reorderWithoutQueuedTasksShowsNoticeAndDoesNotOpen() = runTest(dispatcher.scheduler) {
        val repo = repoWith(tasks = listOf(task(1, DownloadTaskStatus.COMPLETED)))
        val vm = createViewModel(repo)
        vm.openReorder()
        assertFalse(vm.uiState.value.reorderOpen)
        assertEquals(DownloadNotice.NoQueuedTasks, vm.uiState.value.notice)
        assertTrue(repo.reorderRequests.isEmpty())
    }

    @Test
    fun detailPagesFollowFocusedTaskAndLiveUpdates() = runTest(dispatcher.scheduler) {
        val repo = repoWith(
            tasks = listOf(
                task(1, DownloadTaskStatus.DOWNLOADING, createdAt = 10L),
                task(2, DownloadTaskStatus.COMPLETED),
            ),
            pages = mapOf(
                1L to donePages(1, 2),
                2L to donePages(2, 3, bytesEach = 250L),
            ),
        )
        val vm = createViewModel(repo)
        advanceUntilIdle()
        assertEquals(1L, vm.uiState.value.focusedEntry()?.task?.id)
        assertEquals(listOf(0, 1), vm.uiState.value.detailPages.map { it.pageIndex })
        assertTrue(vm.uiState.value.detailPages.all { it.taskId == 1L })

        vm.onTaskClick(repo.tasksFlow.value.first { it.id == 2L })
        advanceUntilIdle()
        assertEquals(2L, vm.uiState.value.focusedEntry()?.task?.id)
        assertEquals(listOf(0, 1, 2), vm.uiState.value.detailPages.map { it.pageIndex })
        assertTrue(vm.uiState.value.detailPages.all { it.taskId == 2L })

        repo.pagesFlow.value = repo.pagesFlow.value + (
            2L to donePages(2, 3, bytesEach = 250L) + DownloadPage(
                id = 999L,
                taskId = 2L,
                pageIndex = 3,
                status = DownloadPageStatus.FAILED,
                errorMessage = "error_http",
            )
            )
        advanceUntilIdle()
        val updated = vm.uiState.value.detailPages
        assertEquals(4, updated.size)
        assertEquals(DownloadPageStatus.FAILED, updated.last().status)
        assertEquals("error_http", updated.last().errorMessage)
    }

    @Test
    fun retryDetailPageCallsControllerAndSurfacesSuccessRejectedAndFailure() = runTest(dispatcher.scheduler) {
        val repo = repoWith(tasks = listOf(task(1, DownloadTaskStatus.FAILED)))
        val controller = FakeDownloadController()
        val vm = createViewModel(repo, controller)

        vm.retryDetailPage(1L, 3)
        advanceUntilIdle()
        assertEquals(listOf(1L to 3), controller.retryPageCalls)
        assertEquals(DownloadNotice.PageRetried(4), vm.uiState.value.notice)
        assertFalse(vm.uiState.value.mutating)

        controller.onRetryPage = { taskId, pageIndex ->
            AppResult.Success(
                DownloadPageUpdate.Rejected(
                    DownloadPageRejection(
                        from = DownloadPageStatus.PENDING,
                        event = DownloadPageEvent.Start,
                        reason = DownloadRejectionReason.RETRY_LIMIT_REACHED,
                        detail = "limit",
                    ),
                ),
            )
        }
        vm.dismissNotice()
        vm.retryDetailPage(1L, 1)
        advanceUntilIdle()
        assertEquals(
            DownloadNotice.ActionFailed(AppError.Storage(detail = DownloadErrors.PAGE_FAILED)),
            vm.uiState.value.notice,
        )

        controller.onRetryPage = { _, _ -> AppResult.Failure(AppError.Storage("boom")) }
        vm.dismissNotice()
        vm.retryDetailPage(1L, 2)
        advanceUntilIdle()
        assertEquals(DownloadNotice.ActionFailed(AppError.Storage("boom")), vm.uiState.value.notice)
    }

    @Test
    fun singleDeleteRequiresConfirmationAndDeletesOnlyThatTask() = runTest(dispatcher.scheduler) {
        val repo = repoWith(
            tasks = listOf(
                task(1, DownloadTaskStatus.COMPLETED),
                task(2, DownloadTaskStatus.COMPLETED),
            ),
        )
        val controller = FakeDownloadController()
        val vm = createViewModel(repo, controller)
        vm.onTaskClick(repo.tasksFlow.value.first { it.id == 2L })
        advanceUntilIdle()

        vm.requestSingleDelete(2L)
        assertEquals(2L, vm.uiState.value.singleDeleteTaskId)
        vm.dismissSingleDelete()
        assertNull(vm.uiState.value.singleDeleteTaskId)
        assertTrue(controller.deleteCalls.isEmpty())

        vm.requestSingleDelete(2L)
        vm.confirmSingleDelete()
        advanceUntilIdle()
        assertEquals(listOf(listOf(2L)), controller.deleteCalls)
        assertNull(vm.uiState.value.singleDeleteTaskId)
        assertEquals(DownloadNotice.Deleted(1), vm.uiState.value.notice)
        assertNull(vm.uiState.value.focusedTaskId)
        assertFalse(vm.uiState.value.detailOpen)

        controller.onDelete = { AppResult.Failure(AppError.Storage("delete_failed")) }
        vm.dismissNotice()
        vm.requestSingleDelete(1L)
        vm.confirmSingleDelete()
        advanceUntilIdle()
        assertNull(vm.uiState.value.singleDeleteTaskId)
        assertEquals(DownloadNotice.ActionFailed(AppError.Storage("delete_failed")), vm.uiState.value.notice)
    }

    @Test
    fun importArchiveSuccessFocusesNewTaskAndResetsFilters() = runTest(dispatcher.scheduler) {
        val repo = repoWith(
            tasks = listOf(task(1, DownloadTaskStatus.COMPLETED, labelId = 2L)),
            labels = listOf(
                DownloadLabel(1L, "默认", isDefault = true),
                DownloadLabel(2L, "画集", isDefault = false),
            ),
        )
        val importer = FakeDownloadArchiveImporter()
        val imported = DownloadTask(
            id = 99L,
            gid = 10_000_000_000_099L,
            token = "local_10000000000099",
            title = "本地导入",
            pageCount = 5,
            status = DownloadTaskStatus.COMPLETED,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L,
            completedAt = 1_700_000_000_000L,
        )
        var openedBytes = -1
        importer.onImport = { _, openInput ->
            openInput().use { stream -> openedBytes = stream.read() }
            repo.tasksFlow.value = repo.tasksFlow.value + imported
            AppResult.Success(imported)
        }
        val vm = createViewModel(repo, importer = importer)
        advanceUntilIdle()
        vm.selectLabel(2L)
        vm.onKeywordChange("old")
        vm.submitSearch()
        vm.selectTab(DownloadStatusTab.FAILED)
        vm.openMore()
        assertTrue(vm.uiState.value.moreOpen)

        vm.importArchive("moon.cbz") {
            ByteArrayInputStream(byteArrayOf(1, 2, 3))
        }
        advanceUntilIdle()

        assertEquals(listOf("moon.cbz"), importer.requests)
        assertEquals(1, openedBytes)
        val state = vm.uiState.value
        assertFalse(state.importing)
        assertFalse(state.moreOpen)
        assertEquals(99L, state.focusedTaskId)
        assertTrue(state.detailOpen)
        assertEquals(99L, state.openedDetailEntry()?.task?.id)
        assertEquals(DownloadStatusTab.ALL, state.selectedTab)
        assertNull(state.selectedLabelId)
        assertEquals("", state.keywordInput)
        assertEquals("", state.activeKeyword)
        assertEquals(DownloadNotice.Imported("本地导入", 5), state.notice)
    }

    @Test
    fun importArchiveFailureSurfacesImportNoticeAndKeepsFilters() = runTest(dispatcher.scheduler) {
        val repo = repoWith(tasks = listOf(task(1, DownloadTaskStatus.COMPLETED)))
        val importer = FakeDownloadArchiveImporter()
        val vm = createViewModel(repo, importer = importer)
        advanceUntilIdle()
        vm.onKeywordChange("keep")
        vm.submitSearch()
        val error = AppError.Storage(detail = DownloadErrors.ARCHIVE_PATH_TRAVERSAL)
        importer.onImport = { _, _ -> AppResult.Failure(error) }

        vm.importArchive("evil.cbz") { ByteArrayInputStream(ByteArray(0)) }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.importing)
        assertEquals("keep", state.activeKeyword)
        assertEquals(DownloadNotice.ImportFailed(error), state.notice)
        assertTrue(state.notice!!.isError)
        assertNull(state.focusedTaskId)

        importer.onImport = { _, _ -> throw IllegalStateException("stream exploded") }
        vm.dismissNotice()
        vm.importArchive("crash.cbz") { ByteArrayInputStream(ByteArray(0)) }
        advanceUntilIdle()
        assertEquals(
            DownloadNotice.ImportFailed(AppError.Storage("stream exploded")),
            vm.uiState.value.notice,
        )
        assertFalse(vm.uiState.value.importing)
    }

    @Test
    fun fileActionHelpersSetNotices() = runTest(dispatcher.scheduler) {
        val vm = createViewModel(repoWith(tasks = listOf(task(1, DownloadTaskStatus.COMPLETED))))
        vm.onFilesShared(3)
        assertEquals(DownloadNotice.FilesShared(3), vm.uiState.value.notice)
        vm.onShareUnavailable()
        assertEquals(DownloadNotice.ShareUnavailable, vm.uiState.value.notice)
        vm.onDirectoryUnavailable("/files/downloads/task_1")
        assertEquals(DownloadNotice.StoragePath("/files/downloads/task_1"), vm.uiState.value.notice)
    }
}
