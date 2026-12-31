package com.emaki.feature.library

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeFavoritesRepository
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.account.AccountInfo
import com.emaki.domain.account.AccountStatus
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.gallery.PageInfo
import com.emaki.domain.library.FavoriteFolder
import com.emaki.domain.library.FavoriteOrder
import com.emaki.domain.library.FavoritesPage
import kotlinx.coroutines.CompletableDeferred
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class FavoritesViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private fun gallery(index: Int): GallerySummary = FakeGalleryData.summary(index)

    private fun folders(
        counts: Map<Int, Int> = emptyMap(),
        names: Map<Int, String> = emptyMap(),
    ): List<FavoriteFolder> = (0 until 10).map { index ->
        FavoriteFolder(
            index = index,
            name = names[index] ?: "Favorites $index",
            count = counts[index] ?: 0,
            updatedAt = 1_700_000_000_000L,
        )
    }

    private fun page(
        galleries: List<GallerySummary>,
        folder: Int? = 0,
        order: FavoriteOrder = FavoriteOrder.FAVORITED,
        nextCursor: String? = null,
    ): FavoritesPage = FavoritesPage(
        folders = folders(),
        selectedFolder = folder,
        order = order,
        galleries = galleries,
        pagination = PageInfo(nextUrl = nextCursor?.let { "https://e-hentai.org/favorites.php?next=$it" }),
        nextCursor = nextCursor,
    )

    private fun createViewModel(
        repo: FakeFavoritesRepository = FakeFavoritesRepository(),
        account: FakeAccountRepository = FakeAccountRepository(signedIn = true),
    ) = FavoritesViewModel(repo, account)

    @Test
    fun signedOutUserSeesGuidanceAndLoadsAfterLogin() = runTest(dispatcher.scheduler) {
        val repo = FakeFavoritesRepository()
        val account = FakeAccountRepository(signedIn = false)
        val vm = createViewModel(repo, account)
        vm.start()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.accountResolved)
        assertFalse(vm.uiState.value.signedIn)
        assertTrue(repo.refreshRequests.isEmpty())

        repo.onRefreshFavorites = { request -> AppResult.Success(page(listOf(gallery(1), gallery(2)), request.folderIndex)) }
        account.signedIn = true
        account.setAccountInfo(AccountInfo(status = AccountStatus.SIGNED_IN, username = "reader", hasStoredCookies = true))
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.signedIn)
        assertEquals(1, repo.refreshRequests.size)
        assertEquals(listOf(1L, 2L), state.items.map { it.gid })
    }

    @Test
    fun signedInUserLoadsFirstPageAndFolders() = runTest(dispatcher.scheduler) {
        val repo = FakeFavoritesRepository()
        repo.folders.value = folders(counts = mapOf(0 to 67), names = mapOf(0 to "默认"))
        repo.onRefreshFavorites = { request ->
            AppResult.Success(
                FavoritesPage(
                    folders = repo.folders.value,
                    selectedFolder = 0,
                    order = FavoriteOrder.FAVORITED,
                    galleries = listOf(gallery(1), gallery(2)),
                    pagination = PageInfo(nextUrl = "https://e-hentai.org/favorites.php?favcat=0&next=2-100"),
                    nextCursor = "2-100",
                    resultCount = "67",
                ),
            )
        }
        val vm = createViewModel(repo)
        vm.start()
        advanceUntilIdle()

        val request = repo.refreshRequests.single()
        assertEquals(0, request.folderIndex)
        assertEquals(FavoriteOrder.FAVORITED, request.order)
        assertNull(request.keyword)
        assertNull(request.nextCursor)
        assertNull(request.dateJump)

        val state = vm.uiState.value
        assertTrue(state.accountResolved)
        assertTrue(state.signedIn)
        assertEquals("默认", state.folders.first().name)
        assertEquals(67, state.folders.first().count)
        assertEquals(listOf(1L, 2L), state.items.map { it.gid })
        assertTrue(state.hasMore)
        assertEquals("2-100", state.nextCursor)
        assertFalse(state.initialLoading)
        assertNull(state.refreshError)
        assertFalse(state.showingSnapshot)
    }

    @Test
    fun loadMoreAppendsDedupedPagesAndSurfacesErrors() = runTest(dispatcher.scheduler) {
        val repo = FakeFavoritesRepository()
        repo.onRefreshFavorites = { request ->
            if (request.nextCursor == null) {
                AppResult.Success(page(listOf(gallery(1), gallery(2)), nextCursor = "2-100"))
            } else {
                AppResult.Success(page(listOf(gallery(2), gallery(3)), nextCursor = null))
            }
        }
        val vm = createViewModel(repo)
        vm.start()
        advanceUntilIdle()

        vm.loadMore()
        advanceUntilIdle()
        assertEquals("2-100", repo.refreshRequests.last().nextCursor)
        assertEquals(listOf(1L, 2L, 3L), vm.uiState.value.items.map { it.gid })
        assertFalse(vm.uiState.value.hasMore)
        assertNull(vm.uiState.value.nextCursor)
        assertFalse(vm.uiState.value.appendLoading)

        // Reload a paginated first page, fail an append, then retry successfully.
        repo.onRefreshFavorites = { request ->
            if (request.nextCursor == null) {
                AppResult.Success(page(listOf(gallery(1), gallery(2)), nextCursor = "2-100"))
            } else {
                AppResult.Failure(AppError.Offline)
            }
        }
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.hasMore)
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(AppError.Offline, vm.uiState.value.appendError)
        assertEquals(listOf(1L, 2L), vm.uiState.value.items.map { it.gid })
        assertFalse(vm.uiState.value.appendLoading)

        repo.onRefreshFavorites = { AppResult.Success(page(listOf(gallery(3)), nextCursor = null)) }
        vm.loadMore()
        advanceUntilIdle()
        assertNull(vm.uiState.value.appendError)
        assertEquals(listOf(1L, 2L, 3L), vm.uiState.value.items.map { it.gid })
    }

    @Test
    fun offlineRefreshShowsMirrorSnapshotReadOnlyAndBlocksEditing() = runTest(dispatcher.scheduler) {
        val repo = FakeFavoritesRepository()
        repo.folders.value = folders(counts = mapOf(0 to 2))
        repo.mirror.value = listOf(gallery(10), gallery(11))
        repo.onRefreshFavorites = { AppResult.Failure(AppError.Offline) }
        val vm = createViewModel(repo)
        vm.start()
        advanceUntilIdle()

        val snapshot = vm.uiState.value
        assertTrue(snapshot.showingSnapshot)
        assertTrue(snapshot.snapshotReadOnly)
        assertTrue(snapshot.readOnly)
        assertEquals(listOf(10L, 11L), snapshot.displayItems.map { it.gid })
        assertEquals(AppError.Offline, snapshot.refreshError)
        assertFalse(snapshot.initialLoading)
        assertFalse(snapshot.isRefreshing)

        vm.toggleSelectionMode()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.selectionMode)
        assertEquals(FavoritesNotice.OfflineReadOnly, vm.uiState.value.notice)

        vm.onCardLongPress(10L)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.selectionMode)
        assertTrue(vm.uiState.value.selectedGids.isEmpty())
        assertTrue(repo.modifyRequests.isEmpty())

        vm.openRenameFolder()
        advanceUntilIdle()
        assertNull(vm.uiState.value.folderDialog)
        assertEquals(FavoritesNotice.OfflineReadOnly, vm.uiState.value.notice)

        repo.onRefreshFavorites = { AppResult.Success(page(listOf(gallery(10), gallery(11), gallery(12)))) }
        vm.refresh()
        advanceUntilIdle()
        val recovered = vm.uiState.value
        assertFalse(recovered.showingSnapshot)
        assertFalse(recovered.snapshotReadOnly)
        assertNull(recovered.refreshError)
        assertEquals(listOf(10L, 11L, 12L), recovered.items.map { it.gid })
    }

    @Test
    fun refreshFailureKeepsExistingItemsAndRetryRecovers() = runTest(dispatcher.scheduler) {
        val repo = FakeFavoritesRepository()
        repo.onRefreshFavorites = { AppResult.Success(page(listOf(gallery(1), gallery(2)))) }
        val vm = createViewModel(repo)
        vm.start()
        advanceUntilIdle()

        repo.onRefreshFavorites = { AppResult.Failure(AppError.Http(500)) }
        vm.refresh()
        advanceUntilIdle()
        val failed = vm.uiState.value
        assertEquals(listOf(1L, 2L), failed.items.map { it.gid })
        assertEquals(AppError.Http(500), failed.refreshError)
        assertFalse(failed.isRefreshing)
        assertFalse(failed.showingSnapshot)

        repo.onRefreshFavorites = { AppResult.Success(page(listOf(gallery(3)))) }
        vm.refresh()
        advanceUntilIdle()
        assertNull(vm.uiState.value.refreshError)
        assertEquals(listOf(3L), vm.uiState.value.items.map { it.gid })
    }

    @Test
    fun folderSwitchResetsSearchAndSelectionAndDiscardsStaleResults() = runTest(dispatcher.scheduler) {
        val repo = FakeFavoritesRepository()
        repo.folders.value = folders()
        val folderOneResult = CompletableDeferred<AppResult<FavoritesPage>>()
        repo.onRefreshFavorites = { request ->
            when {
                request.folderIndex == 1 -> folderOneResult.await()
                request.keyword == "halo" -> AppResult.Success(page(listOf(gallery(5)), folder = 0))
                request.folderIndex == 2 -> AppResult.Success(page(listOf(gallery(4)), folder = 2))
                else -> AppResult.Success(page(listOf(gallery(1), gallery(2)), folder = 0, nextCursor = "2-100"))
            }
        }
        val vm = createViewModel(repo)
        vm.start()
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L), vm.uiState.value.items.map { it.gid })

        vm.onKeywordChange("halo")
        vm.submitSearch()
        advanceUntilIdle()
        assertEquals("halo", vm.uiState.value.activeKeyword)
        assertEquals(listOf(5L), vm.uiState.value.items.map { it.gid })

        vm.exitSelectionMode()
        repo.onRefreshFavorites = { request ->
            when {
                request.folderIndex == 1 -> folderOneResult.await()
                request.folderIndex == 2 -> AppResult.Success(page(listOf(gallery(4)), folder = 2))
                else -> AppResult.Success(page(listOf(gallery(1), gallery(2)), folder = 0, nextCursor = "2-100"))
            }
        }
        vm.refresh()
        advanceUntilIdle()
        vm.onCardLongPress(1L)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.selectionMode)

        vm.selectFolder(1)
        advanceUntilIdle()
        val loading = vm.uiState.value
        assertEquals(1, loading.selectedFolder)
        assertTrue(loading.initialLoading)
        assertTrue(loading.items.isEmpty())
        assertEquals("", loading.keywordInput)
        assertEquals("", loading.activeKeyword)
        assertFalse(loading.selectionMode)
        assertTrue(loading.selectedGids.isEmpty())
        val folderOneRequest = repo.refreshRequests.last()
        assertEquals(1, folderOneRequest.folderIndex)
        assertNull(folderOneRequest.keyword)
        assertNull(folderOneRequest.nextCursor)

        vm.selectFolder(2)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.selectedFolder)
        assertEquals(listOf(4L), vm.uiState.value.items.map { it.gid })
        assertFalse(vm.uiState.value.initialLoading)

        folderOneResult.complete(AppResult.Success(page(listOf(gallery(3)), folder = 1)))
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.selectedFolder)
        assertEquals(listOf(4L), vm.uiState.value.items.map { it.gid })
    }

    @Test
    fun searchOrderAndDateJumpForwardParameters() = runTest(dispatcher.scheduler) {
        val repo = FakeFavoritesRepository()
        repo.onRefreshFavorites = { request ->
            AppResult.Success(page(emptyList(), folder = request.folderIndex, order = request.order))
        }
        val vm = createViewModel(repo)
        vm.start()
        advanceUntilIdle()

        vm.onKeywordChange("  halo  ")
        vm.submitSearch()
        advanceUntilIdle()
        assertEquals("halo", vm.uiState.value.activeKeyword)
        assertEquals("halo", repo.refreshRequests.last().keyword)

        vm.clearSearch()
        advanceUntilIdle()
        assertNull(repo.refreshRequests.last().keyword)
        assertEquals("", vm.uiState.value.keywordInput)
        assertEquals("", vm.uiState.value.activeKeyword)

        vm.selectOrder(FavoriteOrder.PUBLISHED)
        advanceUntilIdle()
        assertEquals(FavoriteOrder.PUBLISHED, vm.uiState.value.order)
        assertEquals(FavoriteOrder.PUBLISHED, repo.refreshRequests.last().order)
        val countBefore = repo.refreshRequests.size
        vm.selectOrder(FavoriteOrder.PUBLISHED)
        advanceUntilIdle()
        assertEquals(countBefore, repo.refreshRequests.size)

        vm.openDateJump()
        assertTrue(vm.uiState.value.dateJumpOpen)
        vm.confirmDateJump("seek=2024-01-02")
        advanceUntilIdle()
        assertFalse(vm.uiState.value.dateJumpOpen)
        assertEquals("seek=2024-01-02", repo.refreshRequests.last().dateJump)
        assertNull(repo.refreshRequests.last().nextCursor)
    }

    @Test
    fun selectionMoveUpdatesItemsNoticeAndFailureKeepsSelection() = runTest(dispatcher.scheduler) {
        val repo = FakeFavoritesRepository()
        repo.onRefreshFavorites = { AppResult.Success(page(listOf(gallery(1), gallery(2), gallery(3)))) }
        val vm = createViewModel(repo)
        vm.start()
        advanceUntilIdle()

        vm.toggleSelectionMode()
        assertTrue(vm.uiState.value.selectionMode)
        vm.toggleSelect(1L)
        vm.toggleSelect(2L)
        assertEquals(setOf(1L, 2L), vm.uiState.value.selectedGids)
        vm.selectAll()
        assertEquals(setOf(1L, 2L, 3L), vm.uiState.value.selectedGids)
        assertTrue(vm.uiState.value.allSelected)
        vm.clearSelection()
        assertTrue(vm.uiState.value.selectedGids.isEmpty())

        vm.toggleSelect(1L)
        vm.openMoveDialog()
        assertTrue(vm.uiState.value.moveDialogOpen)
        vm.moveToFolder(1)
        advanceUntilIdle()

        assertEquals(1, repo.modifyRequests.size)
        val request = repo.modifyRequests.single()
        assertEquals(0, request.folderIndex)
        assertEquals(listOf(1L), request.gids)
        assertEquals(1, request.targetFolder)
        val moved = vm.uiState.value
        assertEquals(listOf(2L, 3L), moved.items.map { it.gid })
        assertFalse(moved.selectionMode)
        assertTrue(moved.selectedGids.isEmpty())
        assertFalse(moved.mutating)
        assertFalse(moved.moveDialogOpen)
        assertEquals(FavoritesNotice.Moved(1, 1), moved.notice)

        repo.onModifyFavorites = { AppResult.Failure(AppError.Storage("db")) }
        vm.onCardLongPress(2L)
        vm.moveToFolder(1)
        advanceUntilIdle()
        val failed = vm.uiState.value
        assertEquals(listOf(2L, 3L), failed.items.map { it.gid })
        assertTrue(failed.selectionMode)
        assertEquals(setOf(2L), failed.selectedGids)
        assertFalse(failed.mutating)
        assertEquals(FavoritesNotice.ActionFailed(AppError.Storage("db")), failed.notice)

        repo.onModifyFavorites = { AppResult.Failure(AppError.AuthRequired("favorite")) }
        vm.moveToFolder(1)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.signedIn)
        assertTrue(vm.uiState.value.items.isEmpty())
        assertTrue(vm.uiState.value.selectedGids.isEmpty())
    }

    @Test
    fun deleteSelectedRequiresConfirmationAndRemovesItems() = runTest(dispatcher.scheduler) {
        val repo = FakeFavoritesRepository()
        repo.onRefreshFavorites = { AppResult.Success(page(listOf(gallery(1), gallery(2)))) }
        val vm = createViewModel(repo)
        vm.start()
        advanceUntilIdle()

        vm.onCardLongPress(1L)
        vm.openDeleteConfirm()
        assertTrue(vm.uiState.value.deleteConfirmOpen)
        vm.dismissDeleteConfirm()
        assertFalse(vm.uiState.value.deleteConfirmOpen)
        assertTrue(repo.modifyRequests.isEmpty())

        vm.openDeleteConfirm()
        vm.deleteSelected()
        advanceUntilIdle()
        val request = repo.modifyRequests.single()
        assertEquals(0, request.folderIndex)
        assertEquals(listOf(1L), request.gids)
        assertNull(request.targetFolder)
        val deleted = vm.uiState.value
        assertEquals(listOf(2L), deleted.items.map { it.gid })
        assertFalse(deleted.selectionMode)
        assertTrue(deleted.selectedGids.isEmpty())
        assertEquals(FavoritesNotice.Removed(1), deleted.notice)

        vm.onCardLongPress(2L)
        repo.onModifyFavorites = { AppResult.Failure(AppError.Offline) }
        vm.deleteSelected()
        advanceUntilIdle()
        assertEquals(FavoritesNotice.ActionFailed(AppError.Offline), vm.uiState.value.notice)
        assertEquals(listOf(2L), vm.uiState.value.items.map { it.gid })
    }

    @Test
    fun folderCreateAndRenameValidateNamesAndSubmit() = runTest(dispatcher.scheduler) {
        val repo = FakeFavoritesRepository()
        repo.folders.value = folders(counts = mapOf(0 to 3))
        repo.onRefreshFavorites = { AppResult.Success(page(listOf(gallery(1)))) }
        repo.onRenameFolder = { index, name ->
            repo.folders.value = repo.folders.value.map {
                if (it.index == index) it.copy(name = name) else it
            }
            AppResult.Success(Unit)
        }
        val vm = createViewModel(repo)
        vm.start()
        advanceUntilIdle()

        vm.openCreateFolder()
        var dialog = vm.uiState.value.folderDialog!!
        assertEquals(FolderDialogMode.CREATE, dialog.mode)
        assertEquals(1, dialog.folderIndex)
        assertEquals("", dialog.name)

        vm.submitFolderName()
        assertEquals(FolderNameError.EMPTY, vm.uiState.value.folderDialog?.error)
        assertTrue(repo.renameRequests.isEmpty())

        vm.onFolderNameChange("a".repeat(21))
        vm.submitFolderName()
        assertEquals(FolderNameError.TOO_LONG, vm.uiState.value.folderDialog?.error)

        vm.onFolderNameChange("Favorites 0")
        vm.submitFolderName()
        assertEquals(FolderNameError.DUPLICATE, vm.uiState.value.folderDialog?.error)
        assertTrue(repo.renameRequests.isEmpty())

        vm.onFolderNameChange("  画集  ")
        vm.submitFolderName()
        advanceUntilIdle()
        assertEquals(FakeFavoritesRepository.RenameRequest(1, "画集"), repo.renameRequests.single())
        assertNull(vm.uiState.value.folderDialog)
        assertEquals(FavoritesNotice.Renamed(FolderDialogMode.CREATE, "画集"), vm.uiState.value.notice)
        assertEquals("画集", vm.uiState.value.folders.first { it.index == 1 }.name)
        vm.dismissNotice()

        vm.openRenameFolder()
        dialog = vm.uiState.value.folderDialog!!
        assertEquals(FolderDialogMode.RENAME, dialog.mode)
        assertEquals(0, dialog.folderIndex)
        assertEquals("Favorites 0", dialog.name)

        repo.onRenameFolder = { _, _ -> AppResult.Failure(AppError.Storage("disk")) }
        vm.onFolderNameChange("主收藏")
        vm.submitFolderName()
        advanceUntilIdle()
        val failed = vm.uiState.value.folderDialog
        assertNotNull(failed)
        assertFalse(failed!!.submitting)
        assertEquals(AppError.Storage("disk"), failed.serverError)
        assertNull(vm.uiState.value.notice)

        repo.onRenameFolder = { _, _ -> AppResult.Success(Unit) }
        vm.onFolderNameChange("主收藏")
        assertNull(vm.uiState.value.folderDialog?.serverError)
        vm.submitFolderName()
        advanceUntilIdle()
        assertNull(vm.uiState.value.folderDialog)
        assertEquals(FakeFavoritesRepository.RenameRequest(0, "主收藏"), repo.renameRequests.last())
        assertEquals(FavoritesNotice.Renamed(FolderDialogMode.RENAME, "主收藏"), vm.uiState.value.notice)

        // No empty slot left for a new folder.
        repo.folders.value = folders(counts = (0 until 10).associateWith { 1 })
        vm.openCreateFolder()
        assertNull(vm.uiState.value.folderDialog)
        assertEquals(FavoritesNotice.FolderSlotsFull, vm.uiState.value.notice)
    }

    @Test
    fun authRequiredOnLoadSignsOutAndShowsLoginGuidance() = runTest(dispatcher.scheduler) {
        val repo = FakeFavoritesRepository()
        repo.onRefreshFavorites = { AppResult.Failure(AppError.AuthRequired("favorite")) }
        val vm = createViewModel(repo)
        vm.start()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.accountResolved)
        assertFalse(state.signedIn)
        assertTrue(state.items.isEmpty())
        assertNull(state.refreshError)
    }

    @Test
    fun localFolderSelectionReadsLocalItemsFiltersAndDeletesWithoutNetwork() = runTest(dispatcher.scheduler) {
        val localFolder = FavoriteFolder(index = -1, name = "本地收藏夹", count = 2, isLocal = true)
        val repo = FakeFavoritesRepository()
        repo.folders.value = listOf(localFolder) + folders(counts = mapOf(0 to 2))
        repo.mirror.value = listOf(gallery(10).copy(title = "本地画集"), gallery(11))
        repo.onRefreshFavorites = { AppResult.Success(page(listOf(gallery(1), gallery(2)), folder = 0)) }
        val vm = createViewModel(repo)
        vm.start()
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L), vm.uiState.value.items.map { it.gid })

        val refreshCount = repo.refreshRequests.size
        vm.selectFolder(-1)
        advanceUntilIdle()

        val local = vm.uiState.value
        assertEquals(-1, local.selectedFolder)
        assertTrue(local.selectedFolderIsLocal)
        assertEquals(listOf(10L, 11L), local.items.map { it.gid })
        assertFalse(local.initialLoading)
        assertEquals(refreshCount, repo.refreshRequests.size)

        vm.onKeywordChange("本地")
        vm.submitSearch()
        advanceUntilIdle()
        assertEquals(listOf(10L), vm.uiState.value.displayItems.map { it.gid })
        assertEquals(refreshCount, repo.refreshRequests.size)

        vm.clearSearch()
        advanceUntilIdle()
        assertEquals(listOf(10L, 11L), vm.uiState.value.displayItems.map { it.gid })

        vm.onCardLongPress(10L)
        vm.openDeleteConfirm()
        vm.deleteSelected()
        advanceUntilIdle()
        assertEquals(listOf(10L), repo.modifyLocalRequests.single().gids)
        assertNull(repo.modifyLocalRequests.single().targetFolder)
        assertEquals(listOf(11L), vm.uiState.value.items.map { it.gid })
        assertTrue(repo.modifyRequests.isEmpty())

        repo.folders.value = repo.folders.value + FavoriteFolder(
            index = -2,
            name = "本地画集",
            count = 0,
            isLocal = true,
        )
        advanceUntilIdle()
        vm.onCardLongPress(11L)
        vm.moveToFolder(-2)
        advanceUntilIdle()
        assertEquals(listOf(11L), repo.modifyLocalRequests.last().gids)
        assertEquals(-2, repo.modifyLocalRequests.last().targetFolder)
        assertEquals(FavoritesNotice.Moved(1, -2), vm.uiState.value.notice)
        assertTrue(repo.modifyRequests.isEmpty())
    }

    @Test
    fun createLocalFolderValidatesDuplicatesAndSubmits() = runTest(dispatcher.scheduler) {
        val repo = FakeFavoritesRepository()
        repo.folders.value = listOf(
            FavoriteFolder(index = -1, name = "本地收藏夹", count = 0, isLocal = true),
        ) + folders()
        repo.onRefreshFavorites = { AppResult.Success(page(emptyList(), folder = 0)) }
        val vm = createViewModel(repo)
        vm.start()
        advanceUntilIdle()

        vm.openFolderCreateMenu()
        assertTrue(vm.uiState.value.folderCreateMenuOpen)
        vm.openCreateLocalFolder()
        val dialog = vm.uiState.value.folderDialog!!
        assertTrue(dialog.local)
        assertEquals(FolderDialogMode.CREATE, dialog.mode)
        assertFalse(vm.uiState.value.folderCreateMenuOpen)

        vm.onFolderNameChange("本地收藏夹")
        vm.submitFolderName()
        assertEquals(FolderNameError.DUPLICATE, vm.uiState.value.folderDialog?.error)
        assertTrue(repo.createLocalFolderRequests.isEmpty())

        vm.onFolderNameChange("  本地画集  ")
        vm.submitFolderName()
        advanceUntilIdle()

        assertEquals(
            listOf(FakeFavoritesRepository.CreateLocalFolderRequest("本地画集")),
            repo.createLocalFolderRequests,
        )
        assertNull(vm.uiState.value.folderDialog)
        assertEquals(FavoritesNotice.Renamed(FolderDialogMode.CREATE, "本地画集"), vm.uiState.value.notice)
        assertTrue(repo.folders.value.any { it.isLocal && it.index == -2 && it.name == "本地画集" })
    }

    @Test
    fun localFolderRenameUsesLocalDialogFlagAndSubmitsNegativeKey() = runTest(dispatcher.scheduler) {
        val repo = FakeFavoritesRepository()
        repo.folders.value = listOf(
            FavoriteFolder(index = -1, name = "本地收藏夹", count = 0, isLocal = true),
        ) + folders()
        repo.onRefreshFavorites = { AppResult.Success(page(emptyList(), folder = 0)) }
        val vm = createViewModel(repo)
        vm.start()
        advanceUntilIdle()

        vm.selectFolder(-1)
        advanceUntilIdle()
        vm.openRenameFolder()
        val dialog = vm.uiState.value.folderDialog!!
        assertTrue(dialog.local)
        assertEquals(FolderDialogMode.RENAME, dialog.mode)
        assertEquals(-1, dialog.folderIndex)
        assertEquals("本地收藏夹", dialog.name)

        vm.onFolderNameChange("本机收藏")
        vm.submitFolderName()
        advanceUntilIdle()

        assertEquals(FakeFavoritesRepository.RenameRequest(-1, "本机收藏"), repo.renameRequests.single())
        assertEquals(FavoritesNotice.Renamed(FolderDialogMode.RENAME, "本机收藏"), vm.uiState.value.notice)
    }
}
