package com.emaki.domain.gallery

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Local reading progress for one gallery, rendered as a marker on gallery list cards. */
data class GalleryReadProgress(
    val readPage: Int,
    val totalPages: Int,
) {
    /** Pages actually read, clamped to the known page count. */
    val normalizedReadPage: Int
        get() = if (totalPages <= 0) 0 else readPage.coerceIn(0, totalPages)

    val isCompleted: Boolean
        get() = totalPages > 0 && normalizedReadPage >= totalPages

    val fraction: Float
        get() = if (totalPages <= 0) 0f else normalizedReadPage.toFloat() / totalPages
}

/** Locally known gallery states rendered as badges on gallery list cards. */
data class GalleryMarkers(
    val favoritedGids: Set<Long> = emptySet(),
    val downloadedGids: Set<Long> = emptySet(),
    /** Local reading progress from history (only entries with a known page count and read pages). */
    val readProgress: Map<Long, GalleryReadProgress> = emptyMap(),
)

/** Local-only status markers (favorites mirror / cached detail / download queue / history) for card badges. */
interface GalleryMarkerRepository {
    fun observeMarkers(): Flow<GalleryMarkers>
}

object EmptyGalleryMarkerRepository : GalleryMarkerRepository {
    override fun observeMarkers(): Flow<GalleryMarkers> = flowOf(GalleryMarkers())
}
