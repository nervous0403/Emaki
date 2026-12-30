package com.emaki.feature.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.emaki.core.designsystem.components.FolioGalleryCardData
import com.emaki.core.designsystem.components.FolioGalleryCardTag
import com.emaki.core.designsystem.theme.FolioCategory
import com.emaki.core.designsystem.theme.FolioMetaTone
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GallerySummary
import java.util.Locale

@Composable
internal fun GallerySummary.toFavoriteCardData(): FolioGalleryCardData {
    val author = uploader?.trim()?.takeIf { it.isNotEmpty() }?.let {
        if (it.startsWith("@")) it else "@$it"
    }
    val pages = pageCount?.takeIf { it > 0 }?.let { stringResource(R.string.favorites_pages_format, it) }
    val metaText = listOfNotNull(author, pages).takeIf { it.isNotEmpty() }?.joinToString(" · ")
    val normalizedTags = tags.map { it.trim().lowercase(Locale.ROOT) }
    val cardTags = buildList {
        if (normalizedTags.any { it == "language:chinese" || it == "chinese" || it == "中文" }) {
            add(FolioGalleryCardTag(stringResource(R.string.favorites_tag_chinese), FolioMetaTone.Slate))
        }
    }
    return FolioGalleryCardData(
        title = title,
        category = category.toFavoriteFolioCategory(),
        metaText = metaText,
        rating = rating,
        dateText = shortFavoriteDate(postedAt),
        tags = cardTags,
        isPinned = isPinned,
    )
}

internal fun GalleryCategory.toFavoriteFolioCategory(): FolioCategory? = when (this) {
    GalleryCategory.DOUJINSHI -> FolioCategory.DOUJINSHI
    GalleryCategory.MANGA -> FolioCategory.MANGA
    GalleryCategory.ARTIST_CG -> FolioCategory.ARTIST_CG
    GalleryCategory.GAME_CG -> FolioCategory.GAME_CG
    GalleryCategory.WESTERN -> FolioCategory.WESTERN
    GalleryCategory.NON_H -> FolioCategory.NON_H
    GalleryCategory.IMAGE_SET -> FolioCategory.IMAGE_SET
    GalleryCategory.COSPLAY -> FolioCategory.COSPLAY
    GalleryCategory.ASIAN_PORN -> FolioCategory.ASIAN_PORN
    GalleryCategory.MISC -> FolioCategory.MISC
    GalleryCategory.UNKNOWN -> null
}

private val SHORT_DATE = Regex("\\d{4}-(\\d{2}-\\d{2})")

internal fun shortFavoriteDate(postedAt: String?): String? {
    val raw = postedAt?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return SHORT_DATE.find(raw)?.groupValues?.get(1) ?: raw.take(10)
}
