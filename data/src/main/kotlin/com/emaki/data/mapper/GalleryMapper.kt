package com.emaki.data.mapper

import com.emaki.core.database.entity.FavoriteGalleryEntity
import com.emaki.core.database.entity.GalleryDetailEntity
import com.emaki.core.database.entity.GallerySummaryEntity
import com.emaki.core.parser.GalleryCategory as ParserCategory
import com.emaki.core.parser.GalleryCommentDto
import com.emaki.core.parser.GalleryCommentsPage as ParserCommentsPage
import com.emaki.core.parser.GalleryDetailDto
import com.emaki.core.parser.GalleryListPage as ParserListPage
import com.emaki.core.parser.GalleryPreviewDto
import com.emaki.core.parser.GalleryPreviewItem as ParserPreviewItem
import com.emaki.core.parser.GallerySummary as ParserSummary
import com.emaki.core.parser.PageInfo as ParserPageInfo
import com.emaki.core.parser.PreviewMode as ParserPreviewMode
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GalleryComment
import com.emaki.domain.gallery.GalleryCommentsPage
import com.emaki.domain.gallery.GalleryDetail
import com.emaki.domain.gallery.GalleryListPage
import com.emaki.domain.gallery.GalleryPreview
import com.emaki.domain.gallery.GalleryPreviewItem
import com.emaki.domain.gallery.GalleryPreviewMode
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.gallery.GalleryTagGroup
import com.emaki.domain.gallery.PageInfo

internal fun ParserCategory.toDomain(): GalleryCategory =
    GalleryCategory.entries.firstOrNull { it.name == name } ?: GalleryCategory.UNKNOWN

internal fun String.toDomainCategory(): GalleryCategory =
    GalleryCategory.entries.firstOrNull { it.name == this } ?: GalleryCategory.UNKNOWN

internal fun ParserPageInfo.toDomain(): PageInfo = PageInfo(
    currentPage = currentPage,
    totalPages = totalPages,
    nextUrl = nextUrl,
    prevUrl = prevUrl,
)

internal fun ParserSummary.toDomain(): GallerySummary = GallerySummary(
    gid = gid,
    token = token,
    title = title,
    category = category.toDomain(),
    uploader = uploader,
    postedAt = postedAt,
    pageCount = pageCount,
    rating = rating,
    thumbUrl = thumbUrl,
    thumbWidth = thumbWidth,
    thumbHeight = thumbHeight,
    tags = tags,
    isPinned = isPinned,
)

internal fun ParserListPage.toDomain(): GalleryListPage = GalleryListPage(
    galleries = galleries.map { it.toDomain() },
    pagination = pagination.toDomain(),
    resultCount = resultCount,
)

internal fun ParserPreviewItem.toDomain(): GalleryPreviewItem = GalleryPreviewItem(
    pageNumber = pageNumber,
    pageUrl = pageUrl,
    imageUrl = imageUrl,
    width = width,
    height = height,
    xOffset = xOffset,
    yOffset = yOffset,
    title = title,
)

internal fun GalleryPreviewDto.toDomain(): GalleryPreview = GalleryPreview(
    items = items.map { it.toDomain() },
    mode = when (mode) {
        ParserPreviewMode.NORMAL -> GalleryPreviewMode.NORMAL
        ParserPreviewMode.LARGE -> GalleryPreviewMode.LARGE
    },
    pagination = pagination.toDomain(),
)

internal fun GalleryCommentDto.toDomain(): GalleryComment = GalleryComment(
    id = id,
    user = user,
    postedAt = postedAt,
    postedAtMillis = postedAtMillis,
    contentHtml = contentHtml,
    contentText = contentText,
    score = score,
    isUploaderComment = isUploaderComment,
    voteUpAble = voteUpAble,
    voteUpEd = voteUpEd,
    voteDownAble = voteDownAble,
    voteDownEd = voteDownEd,
    voteState = voteState,
    editable = editable,
    lastEditedAt = lastEditedAt,
    lastEditedAtMillis = lastEditedAtMillis,
)

internal fun ParserCommentsPage.toDomain(): GalleryCommentsPage = GalleryCommentsPage(
    comments = comments.map { it.toDomain() },
    hasMore = hasMore,
)

internal fun GalleryDetailDto.toDomain(
    comments: List<GalleryComment> = emptyList(),
    commentsHasMore: Boolean = false,
): GalleryDetail = GalleryDetail(
    gid = gid,
    token = token,
    title = title,
    titleJpn = titleJpn,
    category = category.toDomain(),
    uploader = uploader,
    postedAt = postedAt,
    parentUrl = parentUrl,
    visible = visible,
    language = language,
    fileSize = fileSize,
    pageCount = pageCount,
    favoriteCount = favoriteCount,
    rating = rating,
    ratingCount = ratingCount,
    isFavorited = isFavorited,
    favoriteName = favoriteName,
    thumbUrl = thumbUrl,
    tags = tags.map { GalleryTagGroup(it.namespace, it.tags) },
    previewPages = previewPages,
    preview = preview?.toDomain(),
    comments = comments,
    commentsHasMore = commentsHasMore,
    apiUid = apiUid,
    apiKey = apiKey,
)

internal fun GalleryDetail.toDetailEntity(cachedAt: Long): GalleryDetailEntity = GalleryDetailEntity(
    gid = gid,
    token = token,
    title = title,
    titleJpn = titleJpn,
    category = category.name,
    uploader = uploader,
    postedAt = postedAt,
    parentUrl = parentUrl,
    visible = visible,
    language = language,
    fileSize = fileSize,
    pageCount = pageCount,
    favoriteCount = favoriteCount,
    rating = rating,
    ratingCount = ratingCount,
    isFavorited = isFavorited,
    favoriteName = favoriteName,
    thumbUrl = thumbUrl,
    tagsJson = JsonFields.encodeTagGroups(tags),
    previewPages = previewPages,
    cachedAt = cachedAt,
)

internal fun GalleryDetailEntity.toDomain(): GalleryDetail = GalleryDetail(
    gid = gid,
    token = token,
    title = title,
    titleJpn = titleJpn,
    category = category.toDomainCategory(),
    uploader = uploader,
    postedAt = postedAt,
    parentUrl = parentUrl,
    visible = visible,
    language = language,
    fileSize = fileSize,
    pageCount = pageCount,
    favoriteCount = favoriteCount,
    rating = rating,
    ratingCount = ratingCount,
    isFavorited = isFavorited,
    favoriteName = favoriteName,
    thumbUrl = thumbUrl,
    tags = JsonFields.decodeTagGroups(tagsJson),
    previewPages = previewPages,
    preview = null,
    comments = emptyList(),
    commentsHasMore = false,
    apiUid = null,
    apiKey = null,
)

internal fun GallerySummary.toSummaryEntity(cachedAt: Long): GallerySummaryEntity = GallerySummaryEntity(
    gid = gid,
    token = token,
    title = title,
    category = category.name,
    uploader = uploader,
    postedAt = postedAt,
    pageCount = pageCount,
    rating = rating,
    thumbUrl = thumbUrl,
    thumbWidth = thumbWidth,
    thumbHeight = thumbHeight,
    tagsJson = JsonFields.encodeStringList(tags),
    cachedAt = cachedAt,
)

internal fun GallerySummaryEntity.toDomain(): GallerySummary = GallerySummary(
    gid = gid,
    token = token,
    title = title,
    category = category.toDomainCategory(),
    uploader = uploader,
    postedAt = postedAt,
    pageCount = pageCount,
    rating = rating,
    thumbUrl = thumbUrl,
    thumbWidth = thumbWidth,
    thumbHeight = thumbHeight,
    tags = JsonFields.decodeStringList(tagsJson),
    isPinned = false,
)

internal fun FavoriteGalleryEntity.toDomainSummary(): GallerySummary = GallerySummary(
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

internal fun GallerySummary.toFavoriteEntity(
    folderIndex: Int,
    syncedAt: Long,
): FavoriteGalleryEntity = FavoriteGalleryEntity(
    gid = gid,
    token = token,
    folderIndex = folderIndex,
    title = title,
    titleJpn = null,
    category = category.name,
    uploader = uploader,
    postedAt = postedAt,
    thumbUrl = thumbUrl,
    pageCount = pageCount,
    rating = rating,
    tagsJson = JsonFields.encodeStringList(tags),
    favoritedAt = null,
    syncedAt = syncedAt,
    pendingSync = false,
)
