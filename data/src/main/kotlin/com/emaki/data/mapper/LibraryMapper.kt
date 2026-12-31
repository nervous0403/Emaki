package com.emaki.data.mapper

import com.emaki.core.database.dao.LocalFavoriteFolderRow
import com.emaki.core.database.entity.BookmarkEntity
import com.emaki.core.database.entity.FavoriteFolderEntity
import com.emaki.core.database.entity.HistoryEntryEntity
import com.emaki.core.database.entity.LocalFavoriteFolderEntity
import com.emaki.core.database.entity.LocalFavoriteGalleryEntity
import com.emaki.core.database.entity.SubscriptionEntity
import com.emaki.core.parser.FavoriteFolder as ParserFavoriteFolder
import com.emaki.core.parser.FavoriteOrder as ParserFavoriteOrder
import com.emaki.core.parser.SubscriptionsPage as ParserSubscriptionsPage
import com.emaki.core.parser.TopListBoard as ParserTopListBoard
import com.emaki.core.parser.TopListCategory as ParserTopListCategory
import com.emaki.core.parser.TopListEntry as ParserTopListEntry
import com.emaki.core.parser.TopListGalleryPage as ParserTopListGalleryPage
import com.emaki.core.parser.TopListPage as ParserTopListPage
import com.emaki.core.parser.TopListPeriod as ParserTopListPeriod
import com.emaki.core.parser.TopListRankedGallery as ParserTopListRankedGallery
import com.emaki.core.parser.UserTagDto
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.BookmarkColor
import com.emaki.domain.library.FavoriteFolder
import com.emaki.domain.library.FavoriteFolderRules
import com.emaki.domain.library.FavoriteOrder
import com.emaki.domain.library.HistoryEntry
import com.emaki.domain.library.SubscriptionTag
import com.emaki.domain.library.SubscriptionsPage
import com.emaki.domain.toplist.TopListBoard
import com.emaki.domain.toplist.TopListCategory
import com.emaki.domain.toplist.TopListEntry
import com.emaki.domain.toplist.TopListGalleryPage
import com.emaki.domain.toplist.TopListOverview
import com.emaki.domain.toplist.TopListPeriod
import com.emaki.domain.toplist.TopListRankedGallery

internal fun FavoriteOrder.toParser(): ParserFavoriteOrder =
    ParserFavoriteOrder.entries.firstOrNull { it.name == name } ?: ParserFavoriteOrder.FAVORITED

internal fun ParserFavoriteOrder.toDomain(): FavoriteOrder = when (this) {
    ParserFavoriteOrder.PUBLISHED -> FavoriteOrder.PUBLISHED
    ParserFavoriteOrder.FAVORITED -> FavoriteOrder.FAVORITED
}

internal fun ParserFavoriteFolder.toDomain(): FavoriteFolder =
    FavoriteFolder(index = index, name = name, count = count)

internal fun FavoriteFolder.toEntity(updatedAt: Long): FavoriteFolderEntity = FavoriteFolderEntity(
    folderIndex = index,
    name = name,
    galleryCount = count,
    updatedAt = updatedAt,
)

internal fun FavoriteFolderEntity.toDomain(): FavoriteFolder =
    FavoriteFolder(index = folderIndex, name = name, count = galleryCount, updatedAt = updatedAt)

internal fun LocalFavoriteFolderRow.toDomain(): FavoriteFolder = FavoriteFolder(
    index = FavoriteFolderRules.localKey(id),
    name = name,
    count = galleryCount,
    updatedAt = updatedAt,
    isLocal = true,
)

internal fun GallerySummary.toLocalFavoriteEntity(
    folderId: Long,
    now: Long,
): LocalFavoriteGalleryEntity = LocalFavoriteGalleryEntity(
    gid = gid,
    token = token,
    folderId = folderId,
    title = title,
    titleJpn = null,
    category = category.name,
    uploader = uploader,
    postedAt = postedAt,
    thumbUrl = thumbUrl,
    pageCount = pageCount,
    rating = rating,
    tagsJson = JsonFields.encodeStringList(tags),
    favoritedAt = now,
    updatedAt = now,
)

internal fun LocalFavoriteGalleryEntity.toDomainSummary(): GallerySummary = GallerySummary(
    gid = gid,
    token = token,
    title = title,
    category = category.toDomainCategory(),
    uploader = uploader,
    postedAt = postedAt,
    pageCount = pageCount,
    rating = rating,
    thumbUrl = thumbUrl,
    tags = JsonFields.decodeStringList(tagsJson),
    isPinned = false,
)

internal fun ParserSubscriptionsPage.toDomain(): SubscriptionsPage = SubscriptionsPage(
    galleries = galleries.map { it.toDomain() },
    pagination = pagination.toDomain(),
    hasWatchedTags = hasWatchedTags,
    resultCount = resultCount,
)

internal fun HistoryEntry.toEntity(): HistoryEntryEntity = HistoryEntryEntity(
    gid = gid,
    token = token,
    title = title,
    titleJpn = titleJpn,
    category = category.name,
    uploader = uploader,
    postedAt = postedAt,
    thumbUrl = thumbUrl,
    rating = rating,
    language = language,
    readPage = readPage,
    totalPages = totalPages,
    lastReadAt = lastReadAt,
)

internal fun HistoryEntryEntity.toDomain(): HistoryEntry = HistoryEntry(
    gid = gid,
    token = token,
    title = title,
    titleJpn = titleJpn,
    category = category.toDomainCategory(),
    uploader = uploader,
    postedAt = postedAt,
    thumbUrl = thumbUrl,
    rating = rating,
    language = language,
    readPage = readPage,
    totalPages = totalPages,
    lastReadAt = lastReadAt,
)

internal fun Bookmark.toEntity(): BookmarkEntity = BookmarkEntity(
    gid = gid,
    page = page,
    token = token,
    title = title,
    titleJpn = titleJpn,
    category = category.name,
    uploader = uploader,
    postedAt = postedAt,
    thumbUrl = thumbUrl,
    rating = rating,
    language = language,
    note = note,
    color = color.name,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun BookmarkEntity.toDomain(): Bookmark = Bookmark(
    gid = gid,
    token = token,
    title = title,
    titleJpn = titleJpn,
    category = category.toDomainCategory(),
    uploader = uploader,
    postedAt = postedAt,
    thumbUrl = thumbUrl,
    rating = rating,
    language = language,
    page = page,
    color = BookmarkColor.fromStorage(color),
    note = note,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun UserTagDto.toSubscriptionTag(updatedAt: Long): SubscriptionTag = SubscriptionTag(
    namespace = namespace.orEmpty(),
    tag = tag,
    siteTagId = id,
    name = name,
    weight = weight,
    color = color,
    updatedAt = updatedAt,
)

internal fun SubscriptionTag.toEntity(): SubscriptionEntity = SubscriptionEntity(
    namespace = namespace,
    tag = tag,
    siteTagId = siteTagId,
    name = name,
    weight = weight,
    color = color,
    updatedAt = updatedAt,
)

internal fun SubscriptionEntity.toDomain(): SubscriptionTag = SubscriptionTag(
    namespace = namespace,
    tag = tag,
    siteTagId = siteTagId,
    name = name,
    weight = weight,
    color = color,
    updatedAt = updatedAt,
)

internal fun ParserTopListCategory?.toDomain(): TopListCategory? =
    this?.let { raw -> TopListCategory.entries.firstOrNull { it.name == raw.name } }

internal fun ParserTopListPeriod?.toDomain(): TopListPeriod? =
    this?.let { raw -> TopListPeriod.entries.firstOrNull { it.name == raw.name } }

internal fun ParserTopListEntry.toDomain(): TopListEntry = TopListEntry(
    rank = rank,
    title = title,
    url = url,
    gid = gid,
    token = token,
)

internal fun ParserTopListBoard.toDomain(): TopListBoard = TopListBoard(
    topListId = topListId,
    title = title,
    category = category.toDomain(),
    period = period.toDomain(),
    entries = entries.map { it.toDomain() },
)

internal fun ParserTopListPage.toDomain(): TopListOverview = TopListOverview(
    title = title,
    boards = boards.map { it.toDomain() },
)

internal fun ParserTopListRankedGallery.toDomain(): TopListRankedGallery = TopListRankedGallery(
    rank = rank,
    score = score,
    gallery = gallery.toDomain(),
)

internal fun ParserTopListGalleryPage.toDomain(): TopListGalleryPage = TopListGalleryPage(
    title = title,
    rankings = rankings.map { it.toDomain() },
    pagination = pagination.toDomain(),
)
