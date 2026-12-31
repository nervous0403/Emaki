package com.emaki.core.testing

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.account.AccountInfo
import com.emaki.domain.account.AccountRepository
import com.emaki.domain.account.AccountStatus
import com.emaki.domain.account.IdentityCookies
import com.emaki.domain.account.SessionState
import com.emaki.domain.account.SiteConfigSummary
import com.emaki.domain.account.WebCookieImport
import com.emaki.domain.download.DownloadArchiveImporter
import com.emaki.domain.download.DownloadController
import com.emaki.domain.download.DownloadDeleteResult
import com.emaki.domain.download.DownloadEnqueueResult
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadImportRequest
import com.emaki.domain.download.ArchiveImportRules
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.download.DownloadLabelRules
import com.emaki.domain.download.DownloadPage
import com.emaki.domain.download.DownloadPageSpec
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadPageUpdate
import com.emaki.domain.download.DownloadProgress
import com.emaki.domain.download.DownloadQueueRules
import com.emaki.domain.download.DownloadRepairReport
import com.emaki.domain.download.DownloadRequest
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskEvent
import com.emaki.domain.download.DownloadTaskRules
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.download.DownloadTaskUpdate
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.BookmarksRepository
import com.emaki.domain.library.FavoriteFolder
import com.emaki.domain.library.FavoriteFolderRules
import com.emaki.domain.library.FavoriteOrder
import com.emaki.domain.library.FavoritesPage
import com.emaki.domain.library.FavoritesRepository
import com.emaki.domain.library.UploaderBlockRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class FakeAccountRepository(var signedIn: Boolean = true) : AccountRepository {
    private val session = MutableStateFlow(if (signedIn) SessionState.LOGGED_IN else SessionState.LOGGED_OUT)
    private val info = MutableStateFlow(
        AccountInfo(
            status = if (signedIn) AccountStatus.SIGNED_IN else AccountStatus.SIGNED_OUT,
            username = if (signedIn) "reader" else null,
            hasStoredCookies = signedIn,
        ),
    )

    var username: String? = if (signedIn) "reader" else null
    var siteConfig: SiteConfigSummary = SiteConfigSummary()
    var parsePasteResult: IdentityCookies = IdentityCookies()
    var storedIdentity: IdentityCookies = IdentityCookies()
    var refreshCalls: Int = 0
        private set
    var onRefreshSession: suspend () -> AppResult<SessionState> = { AppResult.Success(session.value) }
    var onWebCookieImport: suspend (String?) -> AppResult<WebCookieImport> = {
        AppResult.Success(WebCookieImport(identityComplete = false, importedCount = 0))
    }
    var onManualImport: suspend (String, String, String?) -> AppResult<Unit> = { _, _, _ ->
        AppResult.Success(Unit)
    }
    var onUpdateUsername: suspend (String) -> AppResult<Unit> = { AppResult.Success(Unit) }
    var onSignOut: suspend () -> AppResult<Unit> = { AppResult.Success(Unit) }

    val webCookieImports = mutableListOf<String?>()
    val manualImportRequests = mutableListOf<Triple<String, String, String?>>()
    val usernameUpdates = mutableListOf<String>()
    var signOutCalls: Int = 0
        private set

    override val sessionState: Flow<SessionState> = session

    override val accountInfo: Flow<AccountInfo> = info

    override fun isSignedIn(): Boolean = signedIn

    override fun parseCookiePaste(raw: String): IdentityCookies = parsePasteResult

    override fun storedIdentityCookies(): IdentityCookies = storedIdentity

    override suspend fun updateUsername(username: String): AppResult<Unit> {
        usernameUpdates += username
        val result = onUpdateUsername(username)
        if (result is AppResult.Success) {
            this.username = username
            info.value = info.value.copy(username = username, hasStoredCookies = true)
        }
        return result
    }

    fun setAccountInfo(value: AccountInfo) {
        info.value = value
    }

    override suspend fun importWebViewCookies(cookieHeader: String?): AppResult<WebCookieImport> {
        webCookieImports += cookieHeader
        val result = onWebCookieImport(cookieHeader)
        if (result is AppResult.Success && result.value.identityComplete) {
            signedIn = true
            session.value = SessionState.LOGGED_IN
            info.value = AccountInfo(
                status = AccountStatus.SIGNED_IN,
                username = null,
                siteConfig = siteConfig,
                hasStoredCookies = true,
            )
        }
        return result
    }

    override suspend fun importManualCookies(
        memberId: String,
        passHash: String,
        igneous: String?,
    ): AppResult<Unit> {
        manualImportRequests += Triple(memberId, passHash, igneous)
        val result = onManualImport(memberId, passHash, igneous)
        if (result is AppResult.Success) {
            storedIdentity = IdentityCookies(memberId, passHash, igneous)
            signedIn = true
            session.value = SessionState.LOGGED_IN
            info.value = AccountInfo(
                status = AccountStatus.SIGNED_IN,
                username = null,
                siteConfig = siteConfig,
                hasStoredCookies = true,
            )
        }
        return result
    }

    override suspend fun refreshSession(): AppResult<SessionState> {
        refreshCalls += 1
        val result = onRefreshSession()
        if (result is AppResult.Success) {
            val state = result.value
            val wasSignedIn = signedIn
            session.value = state
            val status = when (state) {
                SessionState.LOGGED_IN -> {
                    signedIn = true
                    AccountStatus.SIGNED_IN
                }
                SessionState.EXHENTAI_FORBIDDEN -> {
                    signedIn = true
                    AccountStatus.EXHENTAI_FORBIDDEN
                }
                SessionState.LOGGED_OUT -> if (wasSignedIn) AccountStatus.EXPIRED else AccountStatus.SIGNED_OUT
                SessionState.UNKNOWN -> AccountStatus.UNKNOWN
            }
            info.value = info.value.copy(
                status = status,
                username = if (
                    status == AccountStatus.SIGNED_IN || status == AccountStatus.EXHENTAI_FORBIDDEN
                ) {
                    username
                } else {
                    info.value.username
                },
                siteConfig = if (status == AccountStatus.SIGNED_OUT) SiteConfigSummary() else siteConfig,
                hasStoredCookies = signedIn,
            )
        }
        return result
    }

    override suspend fun signOut(): AppResult<Unit> {
        signOutCalls += 1
        val result = onSignOut()
        if (result is AppResult.Success) {
            signedIn = false
            username = null
            session.value = SessionState.LOGGED_OUT
            info.value = AccountInfo(status = AccountStatus.SIGNED_OUT, hasStoredCookies = false)
        }
        return result
    }
}

class FakeFavoritesRepository(
    var onAddFavorite: suspend (Long, String, Int, String?) -> AppResult<Unit> = { _, _, _, _ ->
        AppResult.Success(Unit)
    },
) : FavoritesRepository {
    data class AddRequest(
        val gid: Long,
        val token: String,
        val folderIndex: Int,
        val note: String?,
        val summary: GallerySummary? = null,
    )

    data class RefreshRequest(
        val folderIndex: Int?,
        val order: FavoriteOrder,
        val keyword: String?,
        val nextCursor: String?,
        val dateJump: String?,
    )

    data class ModifyRequest(val folderIndex: Int?, val gids: List<Long>, val targetFolder: Int?)
    data class RemoveRequest(val gid: Long, val token: String)
    data class RenameRequest(val folderIndex: Int, val name: String)
    data class AddLocalRequest(
        val gid: Long,
        val token: String,
        val folderIndex: Int,
        val summary: GallerySummary? = null,
    )
    data class ModifyLocalRequest(val gids: List<Long>, val targetFolder: Int?)
    data class CreateLocalFolderRequest(val name: String)

    val folders = MutableStateFlow<List<FavoriteFolder>>(emptyList())
    val mirror = MutableStateFlow<List<GallerySummary>>(emptyList())
    val localFavoriteNames = MutableStateFlow<Map<Long, String>>(emptyMap())
    val addRequests = mutableListOf<AddRequest>()
    val refreshRequests = mutableListOf<RefreshRequest>()
    val modifyRequests = mutableListOf<ModifyRequest>()
    val removeRequests = mutableListOf<RemoveRequest>()
    val renameRequests = mutableListOf<RenameRequest>()
    val addLocalRequests = mutableListOf<AddLocalRequest>()
    val removeLocalRequests = mutableListOf<Long>()
    val modifyLocalRequests = mutableListOf<ModifyLocalRequest>()
    val createLocalFolderRequests = mutableListOf<CreateLocalFolderRequest>()

    var onRefreshFavorites: suspend (RefreshRequest) -> AppResult<FavoritesPage> = { request ->
        AppResult.Success(FavoritesPage(folders = folders.value, selectedFolder = request.folderIndex))
    }
    var onModifyFavorites: suspend (ModifyRequest) -> AppResult<Unit> = { AppResult.Success(Unit) }
    var onRemoveFavorite: suspend (Long, String) -> AppResult<Unit> = { _, _ -> AppResult.Success(Unit) }
    var onRenameFolder: suspend (Int, String) -> AppResult<Unit> = { _, _ -> AppResult.Success(Unit) }
    var onAddLocalFavorite: suspend (AddLocalRequest) -> AppResult<Unit> = { request ->
        val folderName = folders.value.firstOrNull { it.index == request.folderIndex }?.name
            ?: FavoriteFolderRules.DEFAULT_LOCAL_NAME
        localFavoriteNames.value = localFavoriteNames.value + (request.gid to folderName)
        AppResult.Success(Unit)
    }
    var onRemoveLocalFavorite: suspend (Long) -> AppResult<Unit> = { gid ->
        localFavoriteNames.value = localFavoriteNames.value - gid
        AppResult.Success(Unit)
    }
    var onModifyLocalFavorites: suspend (ModifyLocalRequest) -> AppResult<Unit> = { AppResult.Success(Unit) }
    var onCreateLocalFolder: suspend (String) -> AppResult<FavoriteFolder> = { name ->
        val nextId = (folders.value.filter { it.isLocal }.maxOfOrNull { -it.index } ?: 0) + 1L
        val folder = FavoriteFolder(
            index = FavoriteFolderRules.localKey(nextId),
            name = name,
            count = 0,
            updatedAt = 1_700_000_000_000L,
            isLocal = true,
        )
        folders.value = folders.value + folder
        AppResult.Success(folder)
    }

    override fun observeFolders(): Flow<List<FavoriteFolder>> = folders

    override fun observeFavorites(folderIndex: Int?, limit: Int): Flow<List<GallerySummary>> = mirror

    override fun observeLocalFavorite(gid: Long): Flow<String?> =
        localFavoriteNames.map { it[gid] }

    override suspend fun refreshFavorites(
        folderIndex: Int?,
        order: FavoriteOrder,
        keyword: String?,
        nextCursor: String?,
        dateJump: String?,
    ): AppResult<FavoritesPage> {
        val request = RefreshRequest(folderIndex, order, keyword, nextCursor, dateJump)
        refreshRequests += request
        return onRefreshFavorites(request)
    }

    override suspend fun addFavorite(
        gid: Long,
        token: String,
        folderIndex: Int,
        note: String?,
        summary: GallerySummary?,
    ): AppResult<Unit> {
        addRequests += AddRequest(gid, token, folderIndex, note, summary)
        return onAddFavorite(gid, token, folderIndex, note)
    }

    override suspend fun addLocalFavorite(
        gid: Long,
        token: String,
        folderIndex: Int,
        summary: GallerySummary?,
    ): AppResult<Unit> {
        val request = AddLocalRequest(gid, token, folderIndex, summary)
        addLocalRequests += request
        return onAddLocalFavorite(request)
    }

    override suspend fun removeLocalFavorite(gid: Long): AppResult<Unit> {
        removeLocalRequests += gid
        return onRemoveLocalFavorite(gid)
    }

    override suspend fun modifyLocalFavorites(
        gids: List<Long>,
        targetFolder: Int?,
    ): AppResult<Unit> {
        val request = ModifyLocalRequest(gids, targetFolder)
        modifyLocalRequests += request
        return onModifyLocalFavorites(request)
    }

    override suspend fun createLocalFolder(name: String): AppResult<FavoriteFolder> {
        createLocalFolderRequests += CreateLocalFolderRequest(name)
        return onCreateLocalFolder(name)
    }

    override suspend fun modifyFavorites(
        folderIndex: Int?,
        gids: List<Long>,
        targetFolder: Int?,
    ): AppResult<Unit> {
        val request = ModifyRequest(folderIndex, gids, targetFolder)
        modifyRequests += request
        return onModifyFavorites(request)
    }

    override suspend fun removeFavorite(gid: Long, token: String): AppResult<Unit> {
        removeRequests += RemoveRequest(gid, token)
        return onRemoveFavorite(gid, token)
    }

    override suspend fun renameFolder(folderIndex: Int, name: String): AppResult<Unit> {
        renameRequests += RenameRequest(folderIndex, name)
        return onRenameFolder(folderIndex, name)
    }
}

class FakeDownloadRepository : DownloadRepository {
    val labelsFlow = MutableStateFlow(listOf(DownloadLabel(id = 1L, name = "默认", isDefault = true)))
    val tasksFlow = MutableStateFlow<List<DownloadTask>>(emptyList())
    val pagesFlow = MutableStateFlow<Map<Long, List<DownloadPage>>>(emptyMap())
    var onEnqueue: suspend (DownloadRequest) -> AppResult<DownloadEnqueueResult> = { request ->
        AppResult.Success(DownloadEnqueueResult(taskId = request.gid, alreadyQueued = false))
    }
    val requests = mutableListOf<DownloadRequest>()
    val transitionCalls = mutableListOf<Pair<Long, DownloadTaskEvent>>()
    val batchTransitionCalls = mutableListOf<Pair<List<Long>, DownloadTaskEvent>>()
    val movedLabels = mutableListOf<Pair<List<Long>, Long>>()
    val deletedTaskIds = mutableListOf<List<Long>>()
    val resolvedPages = mutableListOf<Pair<Long, List<DownloadPageSpec>>>()
    val reorderRequests = mutableListOf<List<Long>>()
    val deleteLabelRequests = mutableListOf<Long>()
    val labelCreateRequests = mutableListOf<String>()
    val labelRenameRequests = mutableListOf<Pair<Long, String>>()
    val labelReorderRequests = mutableListOf<List<Long>>()
    val taskRenameRequests = mutableListOf<Pair<Long, String>>()
    var onCreateLabel: (suspend (String) -> AppResult<DownloadLabel>)? = null
    var onRenameLabel: (suspend (Long, String) -> AppResult<DownloadLabel>)? = null
    var onDeleteLabel: (suspend (Long) -> AppResult<Boolean>)? = null
    var onRenameTask: (suspend (Long, String) -> AppResult<DownloadTask>)? = null
    var onImportCompletedTask: (suspend (DownloadImportRequest) -> AppResult<DownloadTask>)? = null
    val importRequests = mutableListOf<DownloadImportRequest>()
    var nextTask: DownloadTask? = null
    var deleteResult: DownloadDeleteResult = DownloadDeleteResult(emptyList(), emptyList())
    var repairReport: DownloadRepairReport = DownloadRepairReport.EMPTY

    override fun observeLabels(): Flow<List<DownloadLabel>> = labelsFlow

    override suspend fun enqueue(request: DownloadRequest): AppResult<DownloadEnqueueResult> {
        requests += request
        return onEnqueue(request)
    }

    override fun observeTasks(): Flow<List<DownloadTask>> = tasksFlow

    override fun observeTask(taskId: Long): Flow<DownloadTask?> =
        tasksFlow.map { tasks -> tasks.firstOrNull { it.id == taskId } }

    override fun observePages(taskId: Long): Flow<List<DownloadPage>> =
        pagesFlow.map { pages -> pages[taskId].orEmpty() }

    override fun observeProgress(taskId: Long): Flow<DownloadProgress> =
        combine(tasksFlow, pagesFlow) { tasks, pages ->
            DownloadProgress.from(
                pageCount = tasks.firstOrNull { it.id == taskId }?.pageCount ?: 0,
                pages = pages[taskId].orEmpty(),
            )
        }

    override fun observeTaskProgress(): Flow<Map<Long, DownloadProgress>> =
        combine(tasksFlow, pagesFlow) { tasks, pages ->
            tasks.associate { task ->
                task.id to DownloadProgress.from(
                    pageCount = task.pageCount,
                    pages = pages[task.id].orEmpty(),
                )
            }
        }

    override fun observeStatusCounts(): Flow<Map<DownloadTaskStatus, Int>> =
        tasksFlow.map { tasks -> tasks.groupingBy { it.status }.eachCount() }

    override suspend fun getTask(taskId: Long): AppResult<DownloadTask?> =
        AppResult.Success(tasksFlow.value.firstOrNull { it.id == taskId })

    override suspend fun getPages(taskId: Long): AppResult<List<DownloadPage>> =
        AppResult.Success(pagesFlow.value[taskId].orEmpty())

    override suspend fun renameTask(taskId: Long, title: String): AppResult<DownloadTask> {
        taskRenameRequests += taskId to title
        onRenameTask?.let { return it(taskId, title) }
        val normalized = DownloadTaskRules.normalizeTitle(title)
        if (!DownloadTaskRules.isValidTitle(normalized)) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.TASK_INVALID_TITLE))
        }
        val task = tasksFlow.value.firstOrNull { it.id == taskId }
            ?: return AppResult.Failure(AppError.Storage(detail = DownloadErrors.TASK_MISSING))
        val updated = task.copy(title = normalized)
        tasksFlow.value = tasksFlow.value.map { if (it.id == taskId) updated else it }
        return AppResult.Success(updated)
    }

    override suspend fun createLabel(name: String): AppResult<DownloadLabel> {
        labelCreateRequests += name
        onCreateLabel?.let { return it(name) }
        val normalized = DownloadLabelRules.normalizeName(name)
        if (!DownloadLabelRules.isValidName(normalized)) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.LABEL_INVALID_NAME))
        }
        val labels = labelsFlow.value
        if (labels.any { it.name == normalized }) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.LABEL_DUPLICATE))
        }
        val label = DownloadLabel(
            id = (labels.maxOfOrNull { it.id } ?: DownloadLabelRules.DEFAULT_LABEL_ID) + 1L,
            name = normalized,
            isDefault = false,
        )
        labelsFlow.value = labels + label
        return AppResult.Success(label)
    }

    override suspend fun renameLabel(labelId: Long, name: String): AppResult<DownloadLabel> {
        labelRenameRequests += labelId to name
        onRenameLabel?.let { return it(labelId, name) }
        val normalized = DownloadLabelRules.normalizeName(name)
        if (!DownloadLabelRules.isValidName(normalized)) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.LABEL_INVALID_NAME))
        }
        val labels = labelsFlow.value
        val target = labels.firstOrNull { it.id == labelId }
            ?: return AppResult.Failure(AppError.Storage(detail = DownloadErrors.LABEL_MISSING))
        if (!DownloadLabelRules.canRename(target)) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.LABEL_PROTECTED))
        }
        if (labels.any { it.id != labelId && it.name == normalized }) {
            return AppResult.Failure(AppError.Storage(detail = DownloadErrors.LABEL_DUPLICATE))
        }
        val updated = target.copy(name = normalized)
        labelsFlow.value = labels.map { if (it.id == labelId) updated else it }
        return AppResult.Success(updated)
    }

    override suspend fun reorderLabels(orderedLabelIds: List<Long>): AppResult<List<Long>> {
        labelReorderRequests += orderedLabelIds
        val current = labelsFlow.value
        if (current.isEmpty()) return AppResult.Success(emptyList())
        val order = DownloadLabelRules.reorderLabels(current, orderedLabelIds)
        val byId = current.associateBy { it.id }
        labelsFlow.value = order.mapNotNull { byId[it] }
        return AppResult.Success(order)
    }

    override suspend fun nextTask(): AppResult<DownloadTask?> = AppResult.Success(nextTask)

    override suspend fun nextRunnableTask(excludeIds: Set<Long>): AppResult<DownloadTask?> {
        val runnable = tasksFlow.value.firstOrNull {
            it.status == DownloadTaskStatus.DOWNLOADING && it.id !in excludeIds
        } ?: tasksFlow.value.firstOrNull {
            it.status == DownloadTaskStatus.QUEUED && it.id !in excludeIds
        }
        return AppResult.Success(runnable ?: nextTask)
    }

    override suspend fun transitionTask(
        taskId: Long,
        event: DownloadTaskEvent,
    ): AppResult<DownloadTaskUpdate> {
        transitionCalls += taskId to event
        val task = tasksFlow.value.firstOrNull { it.id == taskId }
            ?: return AppResult.Failure(AppError.Storage(detail = "download_task_not_found"))
        return AppResult.Success(DownloadTaskUpdate.Applied(task, emptyList()))
    }

    override suspend fun transitionTasks(
        taskIds: List<Long>,
        event: DownloadTaskEvent,
    ): AppResult<List<DownloadTaskUpdate>> {
        batchTransitionCalls += taskIds to event
        val updates = taskIds.mapNotNull { id ->
            tasksFlow.value.firstOrNull { it.id == id }?.let { DownloadTaskUpdate.Applied(it, emptyList()) }
        }
        return AppResult.Success(updates)
    }

    override suspend fun resolveTaskPages(
        taskId: Long,
        pages: List<DownloadPageSpec>,
    ): AppResult<DownloadTaskUpdate> {
        resolvedPages += taskId to pages
        val task = tasksFlow.value.firstOrNull { it.id == taskId }
            ?: return AppResult.Failure(AppError.Storage(detail = "download_task_not_found"))
        return AppResult.Success(DownloadTaskUpdate.Applied(task, emptyList()))
    }

    override suspend fun startPage(taskId: Long, pageIndex: Int): AppResult<DownloadPageUpdate> =
        pageUpdate(taskId, pageIndex)

    override suspend fun completePage(
        taskId: Long,
        pageIndex: Int,
        filePath: String,
        sizeBytes: Long?,
    ): AppResult<DownloadPageUpdate> = pageUpdate(taskId, pageIndex)

    override suspend fun failPage(
        taskId: Long,
        pageIndex: Int,
        reason: String,
    ): AppResult<DownloadPageUpdate> = pageUpdate(taskId, pageIndex)

    override suspend fun resetPage(taskId: Long, pageIndex: Int): AppResult<DownloadPageUpdate> =
        pageUpdate(taskId, pageIndex)

    override suspend fun deleteTasks(taskIds: List<Long>): AppResult<DownloadDeleteResult> {
        deletedTaskIds += taskIds
        return AppResult.Success(deleteResult)
    }

    override suspend fun deleteLabel(labelId: Long): AppResult<Boolean> {
        deleteLabelRequests += labelId
        onDeleteLabel?.let { return it(labelId) }
        val labels = labelsFlow.value
        val target = labels.firstOrNull { it.id == labelId } ?: return AppResult.Success(false)
        if (!DownloadLabelRules.canDelete(target)) return AppResult.Success(false)
        labelsFlow.value = labels.filterNot { it.id == labelId }
        tasksFlow.value = tasksFlow.value.map { task ->
            val remaining = (task.labelIds + task.labelId - labelId).ifEmpty {
                setOf(DownloadLabelRules.DEFAULT_LABEL_ID)
            }
            if (task.labelId == labelId || labelId in task.labelIds) {
                val primary = if (task.labelId != labelId) task.labelId else DownloadLabelRules.DEFAULT_LABEL_ID
                task.copy(labelId = primary, labelIds = remaining)
            } else {
                task
            }
        }
        return AppResult.Success(true)
    }

    override suspend fun moveTasksToLabel(taskIds: List<Long>, labelId: Long): AppResult<Int> {
        movedLabels += taskIds to labelId
        val ids = taskIds.toSet()
        tasksFlow.value = tasksFlow.value.map {
            if (it.id in ids) it.copy(labelId = labelId, labelIds = setOf(labelId)) else it
        }
        return AppResult.Success(taskIds.size)
    }

    override suspend fun setTaskLabels(taskId: Long, labelIds: Set<Long>): AppResult<DownloadTask> {
        val task = tasksFlow.value.firstOrNull { it.id == taskId }
            ?: return AppResult.Failure(AppError.Storage(detail = "download_task_missing"))
        val valid = labelIds.filter { id -> labelsFlow.value.any { it.id == id } }.toSet()
        if (valid.isEmpty()) return AppResult.Failure(AppError.Storage(detail = "download_label_missing"))
        val primary = if (task.labelId in valid) task.labelId else valid.first()
        val updated = task.copy(labelId = primary, labelIds = valid)
        tasksFlow.value = tasksFlow.value.map { if (it.id == taskId) updated else it }
        return AppResult.Success(updated)
    }

    override suspend fun reorderQueuedTasks(orderedTaskIds: List<Long>): AppResult<List<Long>> {
        reorderRequests += orderedTaskIds
        val current = tasksFlow.value
        if (current.isEmpty()) return AppResult.Success(emptyList())
        val newOrder = DownloadQueueRules.reorderQueued(current, orderedTaskIds)
        val byId = current.associateBy { it.id }
        tasksFlow.value = newOrder.mapIndexedNotNull { index, id ->
            byId[id]?.copy(sortOrder = index)
        }
        return AppResult.Success(newOrder)
    }

    override suspend fun importCompletedTask(request: DownloadImportRequest): AppResult<DownloadTask> {
        importRequests += request
        onImportCompletedTask?.let { return it(request) }
        val nextId = (tasksFlow.value.maxOfOrNull { it.id } ?: 0L) + 1L
        val gid = ArchiveImportRules.LOCAL_GID_BASE + nextId
        val now = 1_700_000_000_000L + nextId
        val task = DownloadTask(
            id = nextId,
            gid = gid,
            token = ArchiveImportRules.LOCAL_TOKEN_PREFIX + gid,
            title = DownloadTaskRules.normalizeTitle(request.title),
            titleJpn = request.titleJpn,
            category = GalleryCategory.UNKNOWN,
            uploader = request.uploader,
            thumbUrl = request.pages.minByOrNull { it.pageIndex }?.filePath,
            tags = request.tags,
            pageCount = request.pageCount,
            totalBytes = request.totalBytes,
            labelId = request.labelId,
            status = DownloadTaskStatus.COMPLETED,
            sortOrder = (tasksFlow.value.maxOfOrNull { it.sortOrder } ?: -1) + 1,
            saveDir = ArchiveImportRules.parentDirectory(request.pages.minByOrNull { it.pageIndex }?.filePath),
            createdAt = now,
            updatedAt = now,
            completedAt = now,
            sourceGid = request.sourceGid,
        )
        tasksFlow.value = tasksFlow.value + task
        pagesFlow.value = pagesFlow.value + (
            nextId to request.pages.sortedBy { it.pageIndex }.map { page ->
                DownloadPage(
                    id = nextId * 1000 + page.pageIndex,
                    taskId = nextId,
                    pageIndex = page.pageIndex,
                    filePath = page.filePath,
                    status = DownloadPageStatus.DONE,
                    sizeBytes = page.sizeBytes,
                    updatedAt = now,
                )
            }
            )
        return AppResult.Success(task)
    }

    override suspend fun findCompletedImportBySourceGid(sourceGid: Long): AppResult<DownloadTask?> =
        AppResult.Success(
            tasksFlow.value.firstOrNull {
                it.sourceGid == sourceGid && it.status == DownloadTaskStatus.COMPLETED
            },
        )

    override suspend fun repairOnStartup(): AppResult<DownloadRepairReport> =
        AppResult.Success(repairReport)

    private fun pageUpdate(taskId: Long, pageIndex: Int): AppResult<DownloadPageUpdate> {
        val task = tasksFlow.value.firstOrNull { it.id == taskId }
            ?: return AppResult.Failure(AppError.Storage(detail = "download_task_not_found"))
        val page = pagesFlow.value[taskId].orEmpty().firstOrNull { it.pageIndex == pageIndex }
            ?: return AppResult.Failure(AppError.Storage(detail = "download_page_not_found"))
        return AppResult.Success(
            DownloadPageUpdate.Applied(
                page = page.copy(status = page.status),
                task = task,
                effects = emptyList(),
            ),
        )
    }
}

class FakeDownloadController : DownloadController {
    var startCalls = 0
    val stopCalls = mutableListOf<Unit>()
    val pauseCalls = mutableListOf<Long>()
    val resumeCalls = mutableListOf<Long>()
    val cancelCalls = mutableListOf<Long>()
    val retryCalls = mutableListOf<Long>()
    val retryPageCalls = mutableListOf<Pair<Long, Int>>()
    val deleteCalls = mutableListOf<List<Long>>()
    var onStop: (suspend () -> AppResult<Unit>)? = null
    var onPause: (suspend (Long) -> AppResult<DownloadTaskUpdate>)? = null
    var onResume: (suspend (Long) -> AppResult<DownloadTaskUpdate>)? = null
    var onCancel: (suspend (Long) -> AppResult<DownloadTaskUpdate>)? = null
    var onRetry: (suspend (Long) -> AppResult<DownloadTaskUpdate>)? = null
    var onRetryPage: (suspend (Long, Int) -> AppResult<DownloadPageUpdate>)? = null
    var onDelete: (suspend (List<Long>) -> AppResult<DownloadDeleteResult>)? = null

    override fun start() {
        startCalls += 1
    }

    override suspend fun stop(): AppResult<Unit> {
        stopCalls += Unit
        return onStop?.invoke() ?: AppResult.Success(Unit)
    }

    override suspend fun pause(taskId: Long): AppResult<DownloadTaskUpdate> {
        pauseCalls += taskId
        return onPause?.invoke(taskId) ?: taskUpdate(taskId)
    }

    override suspend fun resume(taskId: Long): AppResult<DownloadTaskUpdate> {
        resumeCalls += taskId
        return onResume?.invoke(taskId) ?: taskUpdate(taskId)
    }

    override suspend fun cancel(taskId: Long): AppResult<DownloadTaskUpdate> {
        cancelCalls += taskId
        return onCancel?.invoke(taskId) ?: taskUpdate(taskId)
    }

    override suspend fun retry(taskId: Long): AppResult<DownloadTaskUpdate> {
        retryCalls += taskId
        return onRetry?.invoke(taskId) ?: taskUpdate(taskId)
    }

    override suspend fun retryPage(taskId: Long, pageIndex: Int): AppResult<DownloadPageUpdate> {
        retryPageCalls += taskId to pageIndex
        return onRetryPage?.invoke(taskId, pageIndex) ?: AppResult.Success(
            DownloadPageUpdate.Applied(
                page = DownloadPage(id = taskId, taskId = taskId, pageIndex = pageIndex),
                task = sampleTask(taskId),
                effects = emptyList(),
            ),
        )
    }

    override suspend fun delete(taskIds: List<Long>): AppResult<DownloadDeleteResult> {
        deleteCalls += taskIds
        return onDelete?.invoke(taskIds) ?: AppResult.Success(
            DownloadDeleteResult(deletedTaskIds = taskIds, deletedFiles = emptyList()),
        )
    }

    private fun taskUpdate(taskId: Long): AppResult<DownloadTaskUpdate> =
        AppResult.Success(DownloadTaskUpdate.Applied(sampleTask(taskId), emptyList()))

    private fun sampleTask(taskId: Long): DownloadTask = DownloadTask(
        id = taskId,
        gid = taskId,
        token = "tok-$taskId",
        title = "Task $taskId",
    )
}

class FakeDownloadArchiveImporter : DownloadArchiveImporter {
    val requests = mutableListOf<String>()
    val sourceGids = mutableListOf<Long?>()
    val labelIds = mutableListOf<Long?>()
    var onImport: (suspend (String, () -> java.io.InputStream) -> AppResult<DownloadTask>)? = null

    override suspend fun importArchive(
        displayName: String,
        openInput: () -> java.io.InputStream,
    ): AppResult<DownloadTask> = recordAndImport(displayName, openInput, sourceGid = null, labelId = null)

    override suspend fun importArchiveWithOptions(
        displayName: String,
        openInput: () -> java.io.InputStream,
        sourceGid: Long?,
        labelId: Long?,
    ): AppResult<DownloadTask> = recordAndImport(displayName, openInput, sourceGid, labelId)

    private suspend fun recordAndImport(
        displayName: String,
        openInput: () -> java.io.InputStream,
        sourceGid: Long?,
        labelId: Long?,
    ): AppResult<DownloadTask> {
        requests += displayName
        sourceGids += sourceGid
        labelIds += labelId
        onImport?.let { return it(displayName, openInput) }
        val title = com.emaki.domain.download.ArchiveImportRules.titleFromFileName(displayName)
        val id = 900L + requests.size
        val gid = ArchiveImportRules.LOCAL_GID_BASE + id
        return AppResult.Success(
            DownloadTask(
                id = id,
                gid = gid,
                token = ArchiveImportRules.LOCAL_TOKEN_PREFIX + gid,
                title = title,
                status = DownloadTaskStatus.COMPLETED,
                pageCount = 1,
                labelId = labelId ?: DownloadLabelRules.DEFAULT_LABEL_ID,
                completedAt = 1L,
                createdAt = 1L,
                updatedAt = 1L,
                sourceGid = sourceGid,
            ),
        )
    }
}

class FakeUploaderBlockRepository : UploaderBlockRepository {
    val blocked = MutableStateFlow<List<String>>(emptyList())
    val blockRequests = mutableListOf<String>()
    val unblockRequests = mutableListOf<String>()
    var onBlock: suspend (String) -> AppResult<Unit> = { AppResult.Success(Unit) }
    var onUnblock: suspend (String) -> AppResult<Unit> = { AppResult.Success(Unit) }

    override fun observeBlocked(): Flow<List<String>> = blocked

    override suspend fun block(uploader: String): AppResult<Unit> {
        blockRequests += uploader
        val result = onBlock(uploader)
        if (result is AppResult.Success) {
            blocked.value = (blocked.value + uploader).distinct()
        }
        return result
    }

    override suspend fun unblock(uploader: String): AppResult<Unit> {
        unblockRequests += uploader
        val result = onUnblock(uploader)
        if (result is AppResult.Success) {
            blocked.value = blocked.value - uploader
        }
        return result
    }
}

class FakeBookmarksRepository : BookmarksRepository {
    val items = MutableStateFlow<List<Bookmark>>(emptyList())
    val saved: List<Bookmark> get() = items.value
    var onSave: suspend (Bookmark) -> AppResult<Unit> = { AppResult.Success(Unit) }
    var onRemove: suspend (Long, Int) -> AppResult<Boolean> = { gid, page ->
        AppResult.Success(items.value.any { it.gid == gid && it.page == page })
    }
    var onClear: suspend () -> AppResult<Unit> = { AppResult.Success(Unit) }

    override fun observeAll(): Flow<List<Bookmark>> = items

    override suspend fun get(gid: Long, page: Int): AppResult<Bookmark?> =
        AppResult.Success(items.value.firstOrNull { it.gid == gid && it.page == page })

    override suspend fun save(bookmark: Bookmark): AppResult<Unit> {
        val result = onSave(bookmark)
        if (result is AppResult.Success) {
            items.value = (
                items.value.filterNot { it.gid == bookmark.gid && it.page == bookmark.page } + bookmark
                )
                .sortedWith(
                    compareByDescending<Bookmark> { it.createdAt }
                        .thenByDescending { it.gid }
                        .thenBy { it.page },
                )
        }
        return result
    }

    override suspend fun remove(gid: Long, page: Int): AppResult<Boolean> {
        val result = onRemove(gid, page)
        if (result is AppResult.Success) {
            items.value = items.value.filterNot { it.gid == gid && it.page == page }
        }
        return result
    }

    override suspend fun clear(): AppResult<Unit> {
        val result = onClear()
        if (result is AppResult.Success) items.value = emptyList()
        return result
    }
}
