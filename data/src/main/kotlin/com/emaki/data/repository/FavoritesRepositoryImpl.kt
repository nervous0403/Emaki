package com.emaki.data.repository

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.core.database.dao.FavoriteDao
import com.emaki.core.database.entity.FavoriteFolderEntity
import com.emaki.core.database.entity.FavoriteGalleryEntity
import com.emaki.core.database.entity.LocalFavoriteFolderEntity
import com.emaki.core.parser.FavoritesParser
import com.emaki.core.parser.FavoritesQuery
import com.emaki.core.parser.ParseResult
import com.emaki.core.parser.UConfigForm
import com.emaki.core.parser.UConfigParser
import com.emaki.data.mapper.toDomain
import com.emaki.data.mapper.toDomainSummary
import com.emaki.data.mapper.toEntity
import com.emaki.data.mapper.toFavoriteEntity
import com.emaki.data.mapper.toLocalFavoriteEntity
import com.emaki.data.mapper.toParser
import com.emaki.data.remote.SiteContentSource
import com.emaki.data.remote.toAppError
import com.emaki.data.support.storageCall
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.gallery.PageInfo
import com.emaki.domain.library.FavoriteFolder
import com.emaki.domain.library.FavoriteFolderRules
import com.emaki.domain.library.FavoriteOrder
import com.emaki.domain.library.FavoritesPage
import com.emaki.domain.library.FavoritesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

private sealed interface LocalWriteOutcome {
    data object Success : LocalWriteOutcome
    data class Invalid(val field: String) : LocalWriteOutcome
}

private sealed interface LocalCreateOutcome {
    data class Created(val folder: FavoriteFolder) : LocalCreateOutcome
    data object Duplicate : LocalCreateOutcome
}

class FavoritesRepositoryImpl(
    private val source: SiteContentSource,
    private val favoriteDao: FavoriteDao,
    private val clock: Clock = SystemClock,
) : FavoritesRepository {
    override fun observeFolders(): Flow<List<FavoriteFolder>> = flow {
        ensureDefaultLocalFolder()
        emitAll(
            combine(favoriteDao.observeFolders(), favoriteDao.observeLocalFolders()) { online, local ->
                online.map { it.toDomain() } + local.map { it.toDomain() }
            },
        )
    }

    override fun observeFavorites(folderIndex: Int?, limit: Int): Flow<List<GallerySummary>> {
        val localId = folderIndex?.let(FavoriteFolderRules::localIdOf)
        if (localId != null) {
            return flow {
                ensureDefaultLocalFolder()
                emitAll(
                    favoriteDao.observeLocalGalleries(localId, limit)
                        .map { rows -> rows.map { it.toDomainSummary() } },
                )
            }
        }
        return favoriteDao.observeGalleries(folderIndex, limit, 0)
            .map { rows -> rows.map { it.toDomainSummary() } }
    }

    override fun observeLocalFavorite(gid: Long): Flow<String?> = flow {
        ensureDefaultLocalFolder()
        emitAll(
            favoriteDao.observeLocalFavoriteFolderName(gid)
                .map { rows -> rows.firstOrNull()?.folderName },
        )
    }

    override suspend fun refreshFavorites(
        folderIndex: Int?,
        order: FavoriteOrder,
        keyword: String?,
        nextCursor: String?,
        dateJump: String?,
    ): AppResult<FavoritesPage> {
        val url = source.urlBuilder.favorites(
            FavoritesQuery(
                folder = folderIndex,
                keyword = keyword,
                order = order.toParser(),
                next = nextCursor?.takeIf { it.isNotBlank() },
                dateJump = dateJump?.takeIf { it.isNotBlank() },
            ),
        )
        val html = when (val content = source.getText(url)) {
            is AppResult.Failure -> return content
            is AppResult.Success -> content.value
        }
        return when (val parsed = FavoritesParser.parse(html)) {
            is ParseResult.Success -> {
                val page = parsed.value
                val now = clock.nowEpochMillis()
                val targetFolder = page.selectedFolder ?: folderIndex ?: 0
                val domain = FavoritesPage(
                    folders = page.folders.map { it.toDomain() },
                    selectedFolder = page.selectedFolder,
                    order = page.order?.toDomain(),
                    galleries = page.galleries.map { it.toDomain() },
                    pagination = page.pagination.toDomain(),
                    resultCount = page.resultCount,
                    nextCursor = queryParam(page.pagination.nextUrl, "next"),
                    prevCursor = queryParam(page.pagination.prevUrl, "prev"),
                )
                val keywordBlank = keyword.isNullOrBlank()
                val firstPage = nextCursor == null && keywordBlank
                val sync = storageCall {
                    // Keyword searches are transient views and never overwrite the offline mirror
                    // or the folder counts snapshot.
                    if (keywordBlank) {
                        if (page.folders.isNotEmpty()) {
                            favoriteDao.replaceFolders(page.folders.map { it.toDomain().toEntity(now) })
                        }
                        if (firstPage) {
                            favoriteDao.deleteGalleriesInFolder(targetFolder)
                        }
                        if (page.galleries.isNotEmpty()) {
                            favoriteDao.upsertGalleries(
                                page.galleries.map { it.toDomain().toFavoriteEntity(targetFolder, now) },
                            )
                        }
                    }
                }
                when (sync) {
                    is AppResult.Failure -> sync
                    is AppResult.Success -> AppResult.Success(domain)
                }
            }
            ParseResult.Empty -> AppResult.Success(
                FavoritesPage(
                    folders = emptyList(),
                    selectedFolder = folderIndex,
                    galleries = emptyList(),
                    pagination = PageInfo(),
                ),
            )
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }
    }

    override suspend fun addFavorite(
        gid: Long,
        token: String,
        folderIndex: Int,
        note: String?,
        summary: GallerySummary?,
    ): AppResult<Unit> {
        val cleanToken = token.trim()
        if (gid <= 0 || cleanToken.isEmpty() || folderIndex !in 0..9) {
            return AppResult.Failure(
                AppError.Parse(pageType = "favorite", missingFields = listOf("folder")),
            )
        }
        if (!source.isSignedIn()) {
            return AppResult.Failure(AppError.AuthRequired(reason = "favorite"))
        }
        val form = linkedMapOf(
            "favcat" to folderIndex.toString(),
            "favnote" to note.orEmpty().trim().take(250),
            "submit" to "Apply Changes",
            "update" to "1",
        )
        val html = when (val result = source.postFormText(source.urlBuilder.favoriteAdd(gid, cleanToken), form)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        if (html.contains(NOT_LOGGED_IN, ignoreCase = true)) {
            return AppResult.Failure(AppError.AuthRequired(reason = "favorite"))
        }
        val sync = storageCall {
            updateMirrorAfterAdd(gid, cleanToken, folderIndex, summary, clock.nowEpochMillis())
        }
        return when (sync) {
            is AppResult.Failure -> sync
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    override suspend fun addLocalFavorite(
        gid: Long,
        token: String,
        folderIndex: Int,
        summary: GallerySummary?,
    ): AppResult<Unit> {
        val cleanToken = token.trim()
        val folderId = FavoriteFolderRules.localIdOf(folderIndex)
        val missing = buildList {
            if (gid <= 0L) add("gallery")
            if (cleanToken.isEmpty()) add("token")
            if (folderId == null) add("folder")
        }
        if (missing.isNotEmpty()) {
            return AppResult.Failure(AppError.Parse(pageType = LOCAL_FAVORITE_TYPE, missingFields = missing))
        }
        val targetFolderId = folderId ?: return AppResult.Failure(
            AppError.Parse(pageType = LOCAL_FAVORITE_TYPE, missingFields = listOf("folder")),
        )
        val outcome = storageCall {
            ensureDefaultLocalFolder()
            if (!favoriteDao.localFolderExists(targetFolderId)) {
                LocalWriteOutcome.Invalid("folder")
            } else {
                val now = clock.nowEpochMillis()
                val existing = favoriteDao.getLocalGallery(gid)
                when {
                    existing != null -> {
                        if (existing.folderId != targetFolderId) {
                            favoriteDao.moveLocalGallery(gid, targetFolderId, now)
                            favoriteDao.touchLocalFolder(existing.folderId, now)
                            favoriteDao.touchLocalFolder(targetFolderId, now)
                        }
                        LocalWriteOutcome.Success
                    }
                    summary == null -> LocalWriteOutcome.Invalid("gallery")
                    else -> {
                        favoriteDao.upsertLocalGallery(
                            summary.copy(gid = gid, token = cleanToken)
                                .toLocalFavoriteEntity(targetFolderId, now),
                        )
                        favoriteDao.touchLocalFolder(targetFolderId, now)
                        LocalWriteOutcome.Success
                    }
                }
            }
        }
        return mapLocalWriteOutcome(outcome)
    }

    override suspend fun removeLocalFavorite(gid: Long): AppResult<Unit> {
        if (gid <= 0L) {
            return AppResult.Failure(AppError.Parse(pageType = LOCAL_FAVORITE_TYPE, missingFields = listOf("gallery")))
        }
        return storageCall {
            ensureDefaultLocalFolder()
            val existing = favoriteDao.getLocalGallery(gid)
            if (existing != null) {
                favoriteDao.deleteLocalGallery(gid)
                favoriteDao.touchLocalFolder(existing.folderId, clock.nowEpochMillis())
            }
        }
    }

    override suspend fun modifyLocalFavorites(
        gids: List<Long>,
        targetFolder: Int?,
    ): AppResult<Unit> {
        val cleanGids = gids.distinct()
        val folderId = targetFolder?.let(FavoriteFolderRules::localIdOf)
        val missing = buildList {
            if (cleanGids.isEmpty() || cleanGids.any { it <= 0L }) add("gids")
            if (targetFolder != null && folderId == null) add("folder")
        }
        if (missing.isNotEmpty()) {
            return AppResult.Failure(AppError.Parse(pageType = LOCAL_FAVORITE_TYPE, missingFields = missing))
        }
        val outcome = storageCall {
            ensureDefaultLocalFolder()
            if (folderId != null && !favoriteDao.localFolderExists(folderId)) {
                LocalWriteOutcome.Invalid("folder")
            } else {
                val now = clock.nowEpochMillis()
                val affected = favoriteDao.getLocalGalleriesByGids(cleanGids)
                if (folderId == null) {
                    favoriteDao.deleteLocalGalleriesByGids(cleanGids)
                } else {
                    favoriteDao.moveLocalGalleriesByGids(cleanGids, folderId, now)
                }
                val touched = buildSet {
                    affected.forEach { add(it.folderId) }
                    if (folderId != null && affected.isNotEmpty()) add(folderId)
                }
                touched.forEach { favoriteDao.touchLocalFolder(it, now) }
                LocalWriteOutcome.Success
            }
        }
        return mapLocalWriteOutcome(outcome)
    }

    override suspend fun createLocalFolder(name: String): AppResult<FavoriteFolder> {
        val cleanName = FavoriteFolderRules.normalizeName(name)
        if (!FavoriteFolderRules.isValidName(cleanName)) {
            return AppResult.Failure(
                AppError.Parse(pageType = LOCAL_FOLDER_TYPE, missingFields = listOf("name")),
            )
        }
        val outcome = storageCall {
            ensureDefaultLocalFolder()
            val existing = favoriteDao.getLocalFolders()
            if (existing.any { it.name.equals(cleanName, ignoreCase = true) }) {
                LocalCreateOutcome.Duplicate
            } else {
                val now = clock.nowEpochMillis()
                val sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
                val id = favoriteDao.insertLocalFolder(
                    LocalFavoriteFolderEntity(
                        name = cleanName,
                        sortOrder = sortOrder,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                LocalCreateOutcome.Created(
                    FavoriteFolder(
                        index = FavoriteFolderRules.localKey(id),
                        name = cleanName,
                        count = 0,
                        updatedAt = now,
                        isLocal = true,
                    ),
                )
            }
        }
        return when (outcome) {
            is AppResult.Failure -> outcome
            is AppResult.Success -> when (val value = outcome.value) {
                is LocalCreateOutcome.Created -> AppResult.Success(value.folder)
                LocalCreateOutcome.Duplicate -> AppResult.Failure(
                    AppError.Parse(pageType = LOCAL_FOLDER_TYPE, missingFields = listOf("name"), detail = "duplicate"),
                )
            }
        }
    }

    override suspend fun modifyFavorites(
        folderIndex: Int?,
        gids: List<Long>,
        targetFolder: Int?,
    ): AppResult<Unit> {
        val cleanGids = gids.distinct()
        if (folderIndex != null && folderIndex !in 0..9) {
            return AppResult.Failure(AppError.Parse(pageType = "favorite", missingFields = listOf("folder")))
        }
        if (targetFolder != null && targetFolder !in 0..9) {
            return AppResult.Failure(AppError.Parse(pageType = "favorite", missingFields = listOf("folder")))
        }
        if (cleanGids.isEmpty() || cleanGids.any { it <= 0 }) {
            return AppResult.Failure(AppError.Parse(pageType = "favorite", missingFields = listOf("gids")))
        }
        if (!source.isSignedIn()) {
            return AppResult.Failure(AppError.AuthRequired(reason = "favorite"))
        }
        val ddact = if (targetFolder == null) "delete" else "fav$targetFolder"
        val form = buildList {
            add("ddact" to ddact)
            cleanGids.forEach { add(MODIFY_GIDS_FIELD to it.toString()) }
            add("apply" to "Apply")
        }
        val url = source.urlBuilder.favorites(FavoritesQuery(folder = folderIndex))
        val html = when (val result = source.postFormText(url, form)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        if (html.contains(NOT_LOGGED_IN, ignoreCase = true)) {
            return AppResult.Failure(AppError.AuthRequired(reason = "favorite"))
        }
        val parsed = FavoritesParser.parse(html)
        if (parsed is ParseResult.Restricted) {
            return AppResult.Failure(parsed.toAppError())
        }
        val now = clock.nowEpochMillis()
        val folders = (parsed as? ParseResult.Success)?.value?.folders.orEmpty()
        val sync = storageCall {
            val affected = favoriteDao.getGalleriesByGids(cleanGids)
            if (targetFolder == null) {
                favoriteDao.deleteGalleriesByGids(cleanGids)
            } else {
                favoriteDao.moveGalleriesByGids(cleanGids, targetFolder, now)
            }
            if (folders.isNotEmpty()) {
                favoriteDao.replaceFolders(folders.map { it.toDomain().toEntity(now) })
            } else {
                adjustFolderCounts(affected, targetFolder)
            }
        }
        return when (sync) {
            is AppResult.Failure -> sync
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    override suspend fun removeFavorite(gid: Long, token: String): AppResult<Unit> {
        val cleanToken = token.trim()
        if (gid <= 0 || cleanToken.isEmpty()) {
            return AppResult.Failure(AppError.Parse(pageType = "favorite", missingFields = listOf("gallery")))
        }
        if (!source.isSignedIn()) {
            return AppResult.Failure(AppError.AuthRequired(reason = "favorite"))
        }
        val form = linkedMapOf(
            "favcat" to "favdel",
            "favnote" to "",
            "submit" to "Apply Changes",
            "update" to "1",
        )
        val html = when (val result = source.postFormText(source.urlBuilder.favoriteAdd(gid, cleanToken), form)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        if (html.contains(NOT_LOGGED_IN, ignoreCase = true)) {
            return AppResult.Failure(AppError.AuthRequired(reason = "favorite"))
        }
        val sync = storageCall {
            val existing = favoriteDao.getByGidAndToken(gid, cleanToken)
            favoriteDao.deleteGallery(gid, cleanToken)
            if (existing != null) {
                favoriteDao.adjustFolderCount(existing.folderIndex, -1)
            }
        }
        return when (sync) {
            is AppResult.Failure -> sync
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    override suspend fun renameFolder(folderIndex: Int, name: String): AppResult<Unit> {
        val cleanName = FavoriteFolderRules.normalizeName(name)
        val localId = FavoriteFolderRules.localIdOf(folderIndex)
        if (localId != null) {
            if (!FavoriteFolderRules.isValidName(cleanName)) {
                return AppResult.Failure(
                    AppError.Parse(pageType = LOCAL_FOLDER_TYPE, missingFields = listOf("name")),
                )
            }
            val outcome = storageCall {
                ensureDefaultLocalFolder()
                val existing = favoriteDao.getLocalFolders()
                when {
                    existing.none { it.id == localId } -> LocalWriteOutcome.Invalid("folder")
                    existing.any { it.id != localId && it.name.equals(cleanName, ignoreCase = true) } ->
                        LocalWriteOutcome.Invalid("name")
                    else -> {
                        favoriteDao.renameLocalFolder(localId, cleanName, clock.nowEpochMillis())
                        LocalWriteOutcome.Success
                    }
                }
            }
            return mapLocalWriteOutcome(outcome)
        }
        val missing = buildList {
            if (folderIndex !in 0 until FavoriteFolderRules.SLOT_COUNT) add("folder")
            if (!FavoriteFolderRules.isValidName(cleanName)) add("name")
        }
        if (missing.isNotEmpty()) {
            return AppResult.Failure(AppError.Parse(pageType = "favorite_folder", missingFields = missing))
        }
        if (!source.isSignedIn()) {
            return AppResult.Failure(AppError.AuthRequired(reason = "favorite"))
        }
        val url = source.urlBuilder.uconfig()
        val html = when (val result = source.getText(url)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        val page = when (val parsed = UConfigParser.parse(html)) {
            is ParseResult.Success -> parsed.value
            is ParseResult.Restricted -> return AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> return AppResult.Failure(parsed.toAppError())
            ParseResult.Empty -> return AppResult.Failure(
                AppError.Parse(pageType = "uconfig", missingFields = listOf("sections")),
            )
        }
        val form = UConfigForm.build(page, overrides = mapOf(FAVORITE_FIELD_PREFIX + folderIndex to cleanName))
        val responseHtml = when (val result = source.postFormText(url, form)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        if (responseHtml.contains(NOT_LOGGED_IN, ignoreCase = true)) {
            return AppResult.Failure(AppError.AuthRequired(reason = "favorite"))
        }
        val responsePage = when (val parsed = UConfigParser.parse(responseHtml)) {
            is ParseResult.Success -> parsed.value
            is ParseResult.Restricted -> return AppResult.Failure(parsed.toAppError())
            else -> null
        }
        val names = (responsePage?.favoriteFolderNames() ?: page.favoriteFolderNames()).toMutableMap()
        names[folderIndex] = cleanName
        val now = clock.nowEpochMillis()
        val sync = storageCall {
            val existing = favoriteDao.getFolders().associateBy { it.folderIndex }
            val folders = (0 until FavoriteFolderRules.SLOT_COUNT).map { index ->
                val current = existing[index]
                val resolvedName = names[index]?.takeIf { it.isNotBlank() }
                    ?: current?.name
                    ?: "Favorites $index"
                FavoriteFolderEntity(
                    folderIndex = index,
                    name = resolvedName,
                    galleryCount = current?.galleryCount ?: 0,
                    updatedAt = if (current != null && current.name == resolvedName) {
                        current.updatedAt
                    } else {
                        now
                    },
                )
            }
            favoriteDao.upsertFolders(folders)
        }
        return when (sync) {
            is AppResult.Failure -> sync
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    private suspend fun updateMirrorAfterAdd(
        gid: Long,
        token: String,
        folderIndex: Int,
        summary: GallerySummary?,
        now: Long,
    ) {
        val existing = favoriteDao.getByGidAndToken(gid, token)
        if (existing != null) {
            if (existing.folderIndex == folderIndex) return
            if (favoriteDao.getFolders().none { it.folderIndex == folderIndex }) return
            val moved = favoriteDao.moveGallery(gid, token, folderIndex, now)
            if (moved > 0) {
                favoriteDao.adjustFolderCount(existing.folderIndex, -1)
                favoriteDao.adjustFolderCount(folderIndex, +1)
            }
            return
        }
        // Mirror locally added favorites so gallery cards can show the favorited badge without
        // waiting for a full favorites refresh; the folder FK requires synced folder slots.
        if (summary == null) return
        if (favoriteDao.getFolders().none { it.folderIndex == folderIndex }) return
        favoriteDao.upsertGallery(
            summary.toFavoriteEntity(folderIndex, now).copy(
                gid = gid,
                token = token,
                favoritedAt = now,
            ),
        )
        favoriteDao.adjustFolderCount(folderIndex, +1)
    }

    private suspend fun adjustFolderCounts(
        affected: List<FavoriteGalleryEntity>,
        targetFolder: Int?,
    ) {
        val deltas = HashMap<Int, Int>()
        for (row in affected) {
            if (targetFolder == null) {
                deltas[row.folderIndex] = (deltas[row.folderIndex] ?: 0) - 1
            } else if (row.folderIndex != targetFolder) {
                deltas[row.folderIndex] = (deltas[row.folderIndex] ?: 0) - 1
                deltas[targetFolder] = (deltas[targetFolder] ?: 0) + 1
            }
        }
        for ((index, delta) in deltas) {
            if (delta != 0) favoriteDao.adjustFolderCount(index, delta)
        }
    }

    private suspend fun ensureDefaultLocalFolder() {
        if (favoriteDao.countLocalFolders() == 0) {
            favoriteDao.insertLocalFolderIfAbsent(
                LocalFavoriteFolderEntity(
                    id = LocalFavoriteFolderEntity.DEFAULT_ID,
                    name = FavoriteFolderRules.DEFAULT_LOCAL_NAME,
                    sortOrder = 0,
                    createdAt = 0L,
                    updatedAt = 0L,
                ),
            )
        }
    }

    private fun mapLocalWriteOutcome(outcome: AppResult<LocalWriteOutcome>): AppResult<Unit> =
        when (outcome) {
            is AppResult.Failure -> outcome
            is AppResult.Success -> when (val value = outcome.value) {
                LocalWriteOutcome.Success -> AppResult.Success(Unit)
                is LocalWriteOutcome.Invalid -> AppResult.Failure(
                    AppError.Parse(
                        pageType = LOCAL_FAVORITE_TYPE,
                        missingFields = listOf(value.field),
                    ),
                )
            }
        }

    private fun queryParam(url: String?, name: String): String? {
        if (url.isNullOrBlank()) return null
        val query = url.substringAfter('?', missingDelimiterValue = "")
        if (query.isEmpty()) return null
        return query.split('&')
            .firstOrNull { it.substringBefore('=') == name }
            ?.substringAfter('=', missingDelimiterValue = "")
            ?.takeIf { it.isNotBlank() }
    }

    private companion object {
        const val NOT_LOGGED_IN = "You are not logged in"
        const val MODIFY_GIDS_FIELD = "modifygids[]"
        const val FAVORITE_FIELD_PREFIX = "favorite_"
        const val LOCAL_FAVORITE_TYPE = "local_favorite"
        const val LOCAL_FOLDER_TYPE = "local_favorite_folder"
    }
}
