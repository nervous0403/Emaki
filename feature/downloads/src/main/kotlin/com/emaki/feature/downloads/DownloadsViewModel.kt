package com.emaki.feature.downloads

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.domain.download.DownloadArchiveImporter
import com.emaki.domain.download.DownloadController
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.download.DownloadLabelRules
import com.emaki.domain.download.DownloadPageUpdate
import com.emaki.domain.download.DownloadProgress
import com.emaki.domain.download.DownloadQueueRules
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskRules
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.download.DownloadTaskUpdate
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.InputStream
import javax.inject.Inject
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val repository: DownloadRepository,
    private val controller: DownloadController,
    private val archiveImporter: DownloadArchiveImporter,
    private val clock: Clock = SystemClock,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val _uiState = MutableStateFlow(restoredState())
    val uiState: StateFlow<DownloadsUiState> = _uiState.asStateFlow()

    internal var random: Random = Random.Default

    private var rawTasks: List<DownloadTask> = emptyList()
    private var rawLabels: List<DownloadLabel> = emptyList()
    private var rawProgress: Map<Long, DownloadProgress> = emptyMap()
    private var detailPagesJob: Job? = null
    private var observedDetailTaskId: Long? = null
    private var pendingFocusTaskId: Long? = null

    init {
        viewModelScope.launch {
            _uiState.collect { state ->
                savedStateHandle[KEY_SELECTION_MODE] = state.selectionMode
                savedStateHandle[KEY_SELECTED_TASK_IDS] = state.selectedTaskIds.toLongArray()
            }
        }
        viewModelScope.launch {
            repository.migrateLegacyStorage()
        }
        viewModelScope.launch {
            combine(
                repository.observeTasks(),
                repository.observeLabels(),
                repository.observeTaskProgress(),
            ) { tasks, labels, progress ->
                Triple(tasks, labels, progress)
            }.collect { (tasks, labels, progress) ->
                rawTasks = tasks
                rawLabels = labels
                rawProgress = progress
                rebuild()
            }
        }
    }

    private fun restoredState(): DownloadsUiState {
        val restoredIds = savedStateHandle.get<LongArray>(KEY_SELECTED_TASK_IDS)?.toSet().orEmpty()
        val restoredSelection = savedStateHandle.get<Boolean>(KEY_SELECTION_MODE) == true && restoredIds.isNotEmpty()
        return DownloadsUiState(
            selectionMode = restoredSelection,
            selectedTaskIds = if (restoredSelection) restoredIds else emptySet(),
        )
    }

    private fun rebuild() {
        val current = _uiState.value
        val labelById = rawLabels.associateBy { it.id }
        val allEntries = rawTasks.map { task ->
            DownloadListEntry(
                task = task,
                progress = rawProgress[task.id] ?: DownloadProgress.from(task.pageCount, emptyList()),
                label = labelById[task.labelId],
            )
        }
        val effectiveLabelId = current.selectedLabelId?.takeIf { id -> rawLabels.any { it.id == id } }
        val base = DownloadListFilter.filter(allEntries, effectiveLabelId, current.activeKeyword)
        val taskIds = rawTasks.map { it.id }.toSet()
        val pendingFocus = pendingFocusTaskId
        if (pendingFocus != null && pendingFocus in taskIds) pendingFocusTaskId = null
        val resolvedFocus = when {
            pendingFocus != null && (pendingFocus in taskIds || rawTasks.isEmpty() || pendingFocus == current.focusedTaskId) ->
                pendingFocus
            else -> current.focusedTaskId?.takeIf { it in taskIds }
        }
        val queuedIds = rawTasks.filter { it.status == DownloadTaskStatus.QUEUED }.map { it.id }
        val visibleEntries = DownloadListFilter.visible(base, current.selectedTab, current.sort)
        val reorderIds = if (current.reorderOpen) {
            val ordered = current.reorderIds.filter { it in queuedIds }
            ordered + queuedIds.filterNot { it in ordered }
        } else {
            current.reorderIds
        }
        val detailFocusAvailable = resolvedFocus != null &&
            (visibleEntries.any { it.task.id == resolvedFocus } || resolvedFocus == pendingFocus)
        _uiState.value = current.copy(
            tasks = rawTasks,
            progress = rawProgress,
            labels = rawLabels,
            entries = visibleEntries,
            tabCounts = DownloadListFilter.tabCounts(base),
            labelCounts = rawLabels.associate { label ->
                label.id to rawTasks.count { it.labelId == label.id }
            },
            activeCount = rawTasks.count { DownloadListFilter.isActive(it.status) },
            completedCount = rawTasks.count { it.status == DownloadTaskStatus.COMPLETED },
            usedBytes = rawProgress.values.sumOf { it.doneBytes },
            selectedLabelId = effectiveLabelId,
            selectedTaskIds = current.selectedTaskIds.filter { it in taskIds }.toSet(),
            focusedTaskId = resolvedFocus,
            detailOpen = current.detailOpen && detailFocusAvailable,
            reorderIds = reorderIds,
            nowMillis = clock.nowEpochMillis(),
        )
        syncDetailPages(_uiState.value.focusedEntry()?.task?.id)
    }

    private fun syncDetailPages(taskId: Long?) {
        if (taskId == observedDetailTaskId) return
        observedDetailTaskId = taskId
        detailPagesJob?.cancel()
        detailPagesJob = null
        if (taskId == null) {
            _uiState.update { it.copy(detailPages = emptyList()) }
            return
        }
        _uiState.update { it.copy(detailPages = emptyList()) }
        detailPagesJob = viewModelScope.launch {
            repository.observePages(taskId).collect { pages ->
                if (observedDetailTaskId == taskId) {
                    _uiState.update { state ->
                        if (observedDetailTaskId == taskId) state.copy(detailPages = pages) else state
                    }
                }
            }
        }
    }

    /** Closes the detail pane; selecting a task row reopens it. */
    fun closeDetail() {
        val state = _uiState.value
        if (state.detailClosed && state.focusedTaskId == null) return
        _uiState.update { it.copy(detailClosed = true, focusedTaskId = null, detailOpen = false) }
        syncDetailPages(null)
    }

    fun openSortMenu() = _uiState.update {
        it.copy(sortMenuOpen = true, moreOpen = false)
    }

    fun dismissSortMenu() = _uiState.update { it.copy(sortMenuOpen = false) }

    fun openMore() = _uiState.update {
        it.copy(moreOpen = true, sortMenuOpen = false)
    }

    fun dismissMore() = _uiState.update { it.copy(moreOpen = false) }

    fun selectSort(sort: DownloadSort) = _uiState.update {
        it.copy(sort = sort, sortMenuOpen = false)
    }.also { rebuild() }

    fun selectTab(tab: DownloadStatusTab) {
        if (_uiState.value.selectedTab == tab) return
        _uiState.update { it.copy(selectedTab = tab) }
        rebuild()
    }

    fun selectLabel(labelId: Long?) {
        if (_uiState.value.selectedLabelId == labelId) return
        _uiState.update { it.copy(selectedLabelId = labelId) }
        rebuild()
    }

    fun onKeywordChange(value: String) {
        _uiState.update { it.copy(keywordInput = value.take(MAX_KEYWORD_LENGTH)) }
    }

    fun submitSearch() {
        _uiState.update { it.copy(activeKeyword = it.keywordInput.trim(), moreOpen = false) }
        rebuild()
    }

    fun clearSearch() {
        if (_uiState.value.keywordInput.isEmpty() && _uiState.value.activeKeyword.isEmpty()) return
        _uiState.update { it.copy(keywordInput = "", activeKeyword = "", moreOpen = false) }
        rebuild()
    }

    fun onTaskClick(task: DownloadTask) {
        val state = _uiState.value
        if (state.selectionMode) {
            toggleSelect(task.id)
            return
        }
        pendingFocusTaskId = null
        _uiState.update {
            it.copy(focusedTaskId = task.id, detailClosed = false, detailOpen = true)
        }
        syncDetailPages(task.id)
    }

    fun onTaskActionClick(task: DownloadTask) {
        when (task.status) {
            DownloadTaskStatus.QUEUED -> controller.start()
            DownloadTaskStatus.RESOLVING,
            DownloadTaskStatus.DOWNLOADING,
            -> launchCommand({ controller.pause(task.id) })
            DownloadTaskStatus.PAUSED -> launchCommand({ controller.resume(task.id) })
            DownloadTaskStatus.FAILED -> launchCommand({ controller.retry(task.id) })
            DownloadTaskStatus.COMPLETED,
            DownloadTaskStatus.CANCELED,
            -> Unit
        }
    }

    fun onTaskLongPress(task: DownloadTask) {
        val state = _uiState.value
        if (!state.selectionMode) {
            _uiState.update {
                it.copy(
                    selectionMode = true,
                    selectedTaskIds = setOf(task.id),
                    focusedTaskId = task.id,
                    detailClosed = false,
                    moreOpen = false,
                    sortMenuOpen = false,
                    labelManagerOpen = false,
                )
            }
            syncDetailPages(task.id)
        } else {
            toggleSelect(task.id)
        }
    }

    fun enterSelectionMode() {
        if (_uiState.value.tasks.isEmpty()) return
        _uiState.update {
            it.copy(
                selectionMode = true,
                selectedTaskIds = emptySet(),
                moreOpen = false,
                sortMenuOpen = false,
            )
        }
    }

    fun exitSelection() {
        _uiState.update { it.copy(selectionMode = false, selectedTaskIds = emptySet()) }
    }

    fun selectAll() {
        val ids = _uiState.value.entries.map { it.task.id }.toSet()
        if (ids.isEmpty()) return
        _uiState.update { it.copy(selectionMode = true, selectedTaskIds = ids) }
    }

    fun clearSelection() = exitSelection()

    private fun toggleSelect(taskId: Long) {
        _uiState.update { state ->
            val selected = state.selectedTaskIds
            state.copy(
                selectedTaskIds = if (taskId in selected) selected - taskId else selected + taskId,
            )
        }
    }

    fun startSelected() {
        val ids = _uiState.value.selectedTaskIds
        if (ids.isEmpty() || _uiState.value.mutating) return
        viewModelScope.launch {
            _uiState.update { it.copy(mutating = true) }
            val targets = _uiState.value.tasks.filter { it.id in ids }
            var count = 0
            var startQueue = false
            var failure: AppError? = null
            targets.forEach { task ->
                when (task.status) {
                    DownloadTaskStatus.QUEUED -> {
                        startQueue = true
                        count += 1
                    }
                    DownloadTaskStatus.PAUSED -> when (val result = controller.resume(task.id)) {
                        is AppResult.Success -> if (result.value is DownloadTaskUpdate.Applied) count += 1
                        is AppResult.Failure -> if (failure == null) failure = result.error
                    }
                    DownloadTaskStatus.FAILED -> when (val result = controller.retry(task.id)) {
                        is AppResult.Success -> if (result.value is DownloadTaskUpdate.Applied) count += 1
                        is AppResult.Failure -> if (failure == null) failure = result.error
                    }
                    else -> Unit
                }
            }
            if (startQueue && count > 0) controller.start()
            _uiState.update { state ->
                state.copy(
                    mutating = false,
                    selectionMode = false,
                    selectedTaskIds = emptySet(),
                    notice = when {
                        failure != null -> DownloadNotice.ActionFailed(failure!!)
                        count == 0 -> DownloadNotice.NoEligible
                        else -> DownloadNotice.Started(count)
                    },
                )
            }
        }
    }

    fun pauseSelected() {
        val ids = _uiState.value.selectedTaskIds
        if (ids.isEmpty() || _uiState.value.mutating) return
        viewModelScope.launch {
            _uiState.update { it.copy(mutating = true) }
            val targets = _uiState.value.tasks.filter { it.id in ids }
            var count = 0
            var failure: AppError? = null
            targets.forEach { task ->
                if (task.status == DownloadTaskStatus.RESOLVING ||
                    task.status == DownloadTaskStatus.DOWNLOADING ||
                    task.status == DownloadTaskStatus.QUEUED
                ) {
                    when (val result = controller.pause(task.id)) {
                        is AppResult.Success -> if (result.value is DownloadTaskUpdate.Applied) count += 1
                        is AppResult.Failure -> if (failure == null) failure = result.error
                    }
                }
            }
            _uiState.update { state ->
                state.copy(
                    mutating = false,
                    selectionMode = false,
                    selectedTaskIds = emptySet(),
                    notice = when {
                        count > 0 -> DownloadNotice.Paused(count)
                        failure != null -> DownloadNotice.ActionFailed(failure!!)
                        else -> DownloadNotice.NoEligible
                    },
                )
            }
        }
    }

    fun requestDeleteSelected() {
        if (_uiState.value.selectedTaskIds.isEmpty()) return
        _uiState.update { it.copy(deleteConfirmOpen = true, moveDialogOpen = false) }
    }

    fun dismissDeleteConfirm() = _uiState.update { it.copy(deleteConfirmOpen = false) }

    fun confirmDeleteSelected() {
        if (_uiState.value.mutating) return
        val ids = _uiState.value.selectedTaskIds.toList()
        if (ids.isEmpty()) return
        launchCommand(
            block = { controller.delete(ids) },
            onSuccess = { result ->
                _uiState.update {
                    it.copy(
                        deleteConfirmOpen = false,
                        selectionMode = false,
                        selectedTaskIds = emptySet(),
                        notice = DownloadNotice.Deleted(result.deletedTaskIds.size),
                    )
                }
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        deleteConfirmOpen = false,
                        notice = DownloadNotice.ActionFailed(error),
                    )
                }
            },
        )
    }

    fun requestMoveSelected() {
        if (_uiState.value.selectedTaskIds.isEmpty()) return
        _uiState.update {
            it.copy(
                moveDialogOpen = true,
                moveTargetLabelId = null,
                deleteConfirmOpen = false,
                moreOpen = false,
            )
        }
    }

    fun dismissMoveDialog() = _uiState.update {
        it.copy(moveDialogOpen = false, moveTargetLabelId = null)
    }

    fun selectMoveTarget(labelId: Long) {
        if (_uiState.value.labels.none { it.id == labelId }) return
        _uiState.update { it.copy(moveTargetLabelId = labelId) }
    }

    fun confirmMoveSelected() {
        val state = _uiState.value
        val labelId = state.moveTargetLabelId ?: return
        val label = state.labels.firstOrNull { it.id == labelId } ?: return
        val ids = state.selectedTaskIds.toList()
        if (ids.isEmpty() || state.mutating) return
        launchCommand(
            block = { repository.moveTasksToLabel(ids, labelId) },
            onSuccess = { count ->
                _uiState.update {
                    it.copy(
                        moveDialogOpen = false,
                        moveTargetLabelId = null,
                        selectionMode = false,
                        selectedTaskIds = emptySet(),
                        notice = DownloadNotice.Moved(count, label.name),
                    )
                }
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        moveDialogOpen = false,
                        moveTargetLabelId = null,
                        notice = DownloadNotice.ActionFailed(error),
                    )
                }
            },
        )
    }

    fun shuffleQueued() {
        if (_uiState.value.mutating) return
        val queued = _uiState.value.tasks.filter { it.status == DownloadTaskStatus.QUEUED }
        if (queued.size < 2) {
            _uiState.update {
                it.copy(
                    selectionMode = false,
                    selectedTaskIds = emptySet(),
                    sortMenuOpen = false,
                    notice = DownloadNotice.NoQueuedTasks,
                )
            }
            return
        }
        val order = DownloadQueueRules.shuffledQueued(_uiState.value.tasks, random)
        launchCommand(
            block = { repository.reorderQueuedTasks(order) },
            onSuccess = {
                _uiState.update {
                    it.copy(
                        sort = DownloadSort.QUEUE,
                        selectionMode = false,
                        selectedTaskIds = emptySet(),
                        sortMenuOpen = false,
                        moreOpen = false,
                        notice = DownloadNotice.Shuffled,
                    )
                }
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        selectionMode = false,
                        selectedTaskIds = emptySet(),
                        notice = DownloadNotice.ActionFailed(error),
                    )
                }
            },
        )
    }

    fun openReorder() {
        val queuedIds = _uiState.value.tasks
            .filter { it.status == DownloadTaskStatus.QUEUED }
            .map { it.id }
        if (queuedIds.isEmpty()) {
            _uiState.update {
                it.copy(
                    moreOpen = false,
                    sortMenuOpen = false,
                    notice = DownloadNotice.NoQueuedTasks,
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                reorderOpen = true,
                reorderIds = queuedIds,
                selectionMode = false,
                selectedTaskIds = emptySet(),
                moreOpen = false,
                sortMenuOpen = false,
            )
        }
    }

    fun cancelReorder() = _uiState.update {
        it.copy(reorderOpen = false, reorderIds = emptyList())
    }

    fun moveReorder(from: Int, to: Int) {
        _uiState.update { state ->
            val updated = DownloadReorder.move(state.reorderIds, from, to)
            if (updated == state.reorderIds) state else state.copy(reorderIds = updated)
        }
    }

    fun confirmReorder() {
        val ids = _uiState.value.reorderIds
        if (ids.isEmpty() || _uiState.value.mutating) return
        launchCommand(
            block = { repository.reorderQueuedTasks(ids) },
            onSuccess = {
                _uiState.update {
                    it.copy(
                        reorderOpen = false,
                        reorderIds = emptyList(),
                        sort = DownloadSort.QUEUE,
                        notice = DownloadNotice.QueueReordered,
                    )
                }
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        reorderOpen = false,
                        reorderIds = emptyList(),
                        notice = DownloadNotice.ActionFailed(error),
                    )
                }
            },
        )
    }

    fun openLabelManager() = _uiState.update {
        it.copy(
            labelManagerOpen = true,
            labelManager = LabelManagerState(),
            moreOpen = false,
            sortMenuOpen = false,
        )
    }

    fun dismissLabelManager() = _uiState.update {
        it.copy(labelManagerOpen = false, labelManager = LabelManagerState())
    }

    fun startCreateLabel() {
        val manager = _uiState.value.labelManager
        if (manager.submitting) return
        _uiState.update {
            it.copy(labelManager = LabelManagerState(creating = true))
        }
    }

    fun startRenameLabel(labelId: Long) {
        val state = _uiState.value
        val label = state.labels.firstOrNull { it.id == labelId } ?: return
        if (!DownloadLabelRules.canRename(label) || state.labelManager.submitting) return
        _uiState.update {
            it.copy(
                labelManager = LabelManagerState(editingLabelId = labelId, draft = label.name),
            )
        }
    }

    fun onLabelDraftChange(value: String) {
        val manager = _uiState.value.labelManager
        if (manager.submitting) return
        _uiState.update {
            it.copy(
                labelManager = manager.copy(
                    draft = value.take(MAX_LABEL_DRAFT_LENGTH),
                    error = null,
                    submitError = null,
                ),
            )
        }
    }

    fun cancelLabelEditor() {
        val manager = _uiState.value.labelManager
        if (manager.submitting) return
        _uiState.update {
            it.copy(labelManager = manager.copy(creating = false, editingLabelId = null, draft = "", error = null, submitError = null))
        }
    }

    fun submitLabelEditor() {
        val state = _uiState.value
        val manager = state.labelManager
        if (!manager.editorActive || manager.submitting) return
        val name = DownloadLabelRules.normalizeName(manager.draft)
        val error = when {
            name.isEmpty() -> LabelNameError.EMPTY
            !DownloadLabelRules.isValidName(name) -> LabelNameError.TOO_LONG
            state.labels.any { it.id != manager.editingLabelId && it.name == name } -> LabelNameError.DUPLICATE
            else -> null
        }
        if (error != null) {
            _uiState.update {
                it.copy(labelManager = it.labelManager.copy(error = error, submitError = null))
            }
            return
        }
        val creating = manager.creating
        val editingId = manager.editingLabelId
        viewModelScope.launch {
            _uiState.update {
                it.copy(labelManager = it.labelManager.copy(submitting = true, error = null, submitError = null))
            }
            val result = if (creating) {
                repository.createLabel(name)
            } else if (editingId != null) {
                repository.renameLabel(editingId, name)
            } else {
                return@launch
            }
            when (result) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        labelManager = LabelManagerState(),
                        notice = if (creating) {
                            DownloadNotice.LabelCreated(result.value.name)
                        } else {
                            DownloadNotice.LabelRenamed(result.value.name)
                        },
                    )
                }
                is AppResult.Failure -> _uiState.update { state2 ->
                    val current = state2.labelManager
                    if (!current.editorActive) {
                        state2.copy(notice = DownloadNotice.ActionFailed(result.error))
                    } else {
                        state2.copy(labelManager = current.copy(submitting = false, submitError = result.error))
                    }
                }
            }
        }
    }

    fun requestDeleteLabel(labelId: Long) {
        val state = _uiState.value
        val label = state.labels.firstOrNull { it.id == labelId } ?: return
        if (!DownloadLabelRules.canDelete(label) || state.labelManager.submitting) return
        _uiState.update {
            it.copy(
                labelManager = LabelManagerState(deleteConfirmLabelId = labelId),
            )
        }
    }

    fun dismissDeleteLabel() {
        val manager = _uiState.value.labelManager
        if (manager.submitting) return
        _uiState.update {
            it.copy(labelManager = manager.copy(deleteConfirmLabelId = null))
        }
    }

    fun confirmDeleteLabel() {
        val state = _uiState.value
        val labelId = state.labelManager.deleteConfirmLabelId ?: return
        if (state.labelManager.submitting) return
        val label = state.labels.firstOrNull { it.id == labelId }
        val movedCount = state.labelCounts[labelId] ?: 0
        val labelName = label?.name.orEmpty()
        launchCommand(
            block = { repository.deleteLabel(labelId) },
            onSuccess = { deleted ->
                if (deleted) {
                    _uiState.update {
                        it.copy(
                            labelManagerOpen = false,
                            labelManager = LabelManagerState(),
                            notice = DownloadNotice.LabelDeleted(labelName, movedCount),
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            labelManager = it.labelManager.copy(
                                deleteConfirmLabelId = null,
                                submitError = AppError.Storage(detail = DownloadErrors.LABEL_PROTECTED),
                            ),
                        )
                    }
                }
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        labelManager = it.labelManager.copy(
                            deleteConfirmLabelId = null,
                            submitError = error,
                        ),
                    )
                }
            },
        )
    }

    fun moveLabelUp(labelId: Long) = moveLabel(labelId, -1)

    fun moveLabelDown(labelId: Long) = moveLabel(labelId, +1)

    private fun moveLabel(labelId: Long, delta: Int) {
        val state = _uiState.value
        if (state.mutating || state.labelManager.submitting) return
        val labels = state.labels
        val index = labels.indexOfFirst { it.id == labelId }
        if (index < 0 || !DownloadLabelRules.canRename(labels[index])) return
        val target = index + delta
        if (target !in labels.indices || labels[target].isDefault) return
        val requested = labels.map { it.id }.toMutableList()
        val moved = requested.removeAt(index)
        requested.add(target, moved)
        launchCommand(
            block = { repository.reorderLabels(requested) },
            onSuccess = { _ ->
                _uiState.update { it.copy(labelManager = it.labelManager.copy(submitError = null)) }
            },
            onFailure = { error ->
                _uiState.update { it.copy(notice = DownloadNotice.ActionFailed(error)) }
            },
        )
    }

    fun openRenameTask(taskId: Long) {
        val task = _uiState.value.tasks.firstOrNull { it.id == taskId } ?: return
        _uiState.update {
            it.copy(
                taskRename = TaskRenameDialogState(
                    taskId = task.id,
                    originalTitle = task.title,
                    draft = task.title,
                ),
                moreOpen = false,
            )
        }
    }

    fun onTaskRenameDraftChange(value: String) {
        val dialog = _uiState.value.taskRename ?: return
        if (dialog.submitting) return
        _uiState.update {
            it.copy(
                taskRename = dialog.copy(
                    draft = value.take(MAX_TASK_TITLE_DRAFT_LENGTH),
                    error = null,
                    serverError = null,
                ),
            )
        }
    }

    fun dismissTaskRename() {
        if (_uiState.value.taskRename?.submitting == true) return
        _uiState.update { it.copy(taskRename = null) }
    }

    fun submitTaskRename() {
        val dialog = _uiState.value.taskRename ?: return
        if (dialog.submitting) return
        val title = DownloadTaskRules.normalizeTitle(dialog.draft)
        val error = when {
            title.isEmpty() -> TaskTitleError.EMPTY
            !DownloadTaskRules.isValidTitle(title) -> TaskTitleError.TOO_LONG
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(taskRename = dialog.copy(error = error, serverError = null)) }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(taskRename = dialog.copy(submitting = true, error = null, serverError = null))
            }
            when (val result = repository.renameTask(dialog.taskId, title)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        taskRename = null,
                        notice = DownloadNotice.TaskRenamed(result.value.title),
                    )
                }
                is AppResult.Failure -> _uiState.update { state ->
                    val current = state.taskRename
                    if (current == null) {
                        state.copy(notice = DownloadNotice.ActionFailed(result.error))
                    } else {
                        state.copy(taskRename = current.copy(submitting = false, serverError = result.error))
                    }
                }
            }
        }
    }

    fun dismissNotice() = _uiState.update { it.copy(notice = null) }

    fun retryDetailPage(taskId: Long, pageIndex: Int) {
        if (_uiState.value.mutating) return
        launchCommand(
            block = { controller.retryPage(taskId, pageIndex) },
            onSuccess = { update ->
                if (update is DownloadPageUpdate.Rejected) {
                    _uiState.update {
                        it.copy(
                            notice = DownloadNotice.ActionFailed(
                                AppError.Storage(detail = DownloadErrors.PAGE_FAILED),
                            ),
                        )
                    }
                } else {
                    _uiState.update { it.copy(notice = DownloadNotice.PageRetried(pageIndex + 1)) }
                }
            },
        )
    }

    fun stopActiveTask() {
        if (_uiState.value.mutating) return
        launchCommand(
            block = { controller.stop() },
            onSuccess = {
                _uiState.update { it.copy(notice = DownloadNotice.Stopped) }
            },
        )
    }

    fun requestSingleDelete(taskId: Long) {
        if (_uiState.value.mutating) return
        _uiState.update { it.copy(singleDeleteTaskId = taskId, deleteConfirmOpen = false) }
    }

    fun dismissSingleDelete() {
        if (_uiState.value.mutating) return
        _uiState.update { it.copy(singleDeleteTaskId = null) }
    }

    fun confirmSingleDelete() {
        val taskId = _uiState.value.singleDeleteTaskId ?: return
        if (_uiState.value.mutating) return
        launchCommand(
            block = { controller.delete(listOf(taskId)) },
            onSuccess = { result ->
                _uiState.update { state ->
                    val deletingFocused = state.focusedTaskId == taskId
                    state.copy(
                        singleDeleteTaskId = null,
                        focusedTaskId = if (deletingFocused) null else state.focusedTaskId,
                        detailOpen = if (deletingFocused) false else state.detailOpen,
                        notice = DownloadNotice.Deleted(result.deletedTaskIds.size.coerceAtLeast(1)),
                    )
                }
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(singleDeleteTaskId = null, notice = DownloadNotice.ActionFailed(error))
                }
            },
        )
    }

    fun importArchive(displayName: String, openInput: () -> InputStream) {
        if (_uiState.value.importing) return
        viewModelScope.launch {
            _uiState.update { it.copy(importing = true, moreOpen = false, notice = null) }
            val result = try {
                archiveImporter.importArchive(displayName, openInput)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppResult.Failure(AppError.Storage(error.message ?: DownloadErrors.IMPORT_FAILED))
            }
            when (result) {
                is AppResult.Success -> {
                    pendingFocusTaskId = result.value.id
                    _uiState.update {
                        it.copy(
                            importing = false,
                            focusedTaskId = result.value.id,
                            detailClosed = false,
                            detailOpen = true,
                            selectedTab = DownloadStatusTab.ALL,
                            selectedLabelId = null,
                            keywordInput = "",
                            activeKeyword = "",
                            sort = DownloadSort.NEWEST,
                            selectionMode = false,
                            selectedTaskIds = emptySet(),
                            notice = DownloadNotice.Imported(result.value.title, result.value.pageCount),
                        )
                    }
                    rebuild()
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(importing = false, notice = DownloadNotice.ImportFailed(result.error))
                }
            }
        }
    }

    fun onFilesShared(count: Int) = _uiState.update {
        it.copy(notice = DownloadNotice.FilesShared(count))
    }

    fun onShareUnavailable() = _uiState.update {
        it.copy(notice = DownloadNotice.ShareUnavailable)
    }

    fun onDirectoryUnavailable(path: String) = _uiState.update {
        it.copy(notice = DownloadNotice.StoragePath(path))
    }

    fun onNotificationPermissionDenied() = _uiState.update {
        it.copy(notice = DownloadNotice.NotificationPermissionDenied)
    }

    private fun <T> launchCommand(
        block: suspend () -> AppResult<T>,
        onSuccess: (T) -> Unit = {},
        onFailure: (AppError) -> Unit = { error ->
            _uiState.update { it.copy(notice = DownloadNotice.ActionFailed(error)) }
        },
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(mutating = true) }
            val result = try {
                block()
            } finally {
                _uiState.update { it.copy(mutating = false) }
            }
            when (result) {
                is AppResult.Success -> onSuccess(result.value)
                is AppResult.Failure -> onFailure(result.error)
            }
        }
    }

    internal companion object {
        const val MAX_KEYWORD_LENGTH = 100
        const val MAX_LABEL_DRAFT_LENGTH = 40
        const val MAX_TASK_TITLE_DRAFT_LENGTH = 160
        const val KEY_SELECTION_MODE = "downloads.selection_mode"
        const val KEY_SELECTED_TASK_IDS = "downloads.selected_task_ids"
    }
}
