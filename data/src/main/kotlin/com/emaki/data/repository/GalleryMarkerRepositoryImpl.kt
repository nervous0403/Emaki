package com.emaki.data.repository

import com.emaki.core.database.dao.DownloadDao
import com.emaki.core.database.dao.FavoriteDao
import com.emaki.core.database.dao.GalleryDetailDao
import com.emaki.core.database.dao.HistoryDao
import com.emaki.domain.gallery.GalleryMarkerRepository
import com.emaki.domain.gallery.GalleryMarkers
import com.emaki.domain.gallery.GalleryReadProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

class GalleryMarkerRepositoryImpl(
    private val favoriteDao: FavoriteDao,
    private val detailDao: GalleryDetailDao,
    private val downloadDao: DownloadDao,
    private val historyDao: HistoryDao,
) : GalleryMarkerRepository {
    override fun observeMarkers(): Flow<GalleryMarkers> = combine(
        favoriteDao.observeAllGids(),
        detailDao.observeFavoritedGids(),
        downloadDao.observeAllGids(),
        historyDao.observeReadProgress(),
        favoriteDao.observeAllLocalGids(),
    ) { favoriteGids, detailFavoriteGids, downloadGids, readProgressRows, localFavoriteGids ->
        GalleryMarkers(
            favoritedGids = favoriteGids.toSet() + detailFavoriteGids + localFavoriteGids,
            downloadedGids = downloadGids.toSet(),
            readProgress = readProgressRows.associate { row ->
                row.gid to GalleryReadProgress(readPage = row.readPage, totalPages = row.totalPages)
            },
        )
    }.distinctUntilChanged()
}
