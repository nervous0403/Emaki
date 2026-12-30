package com.emaki.core.testing

import com.emaki.domain.gallery.GalleryMarkerRepository
import com.emaki.domain.gallery.GalleryMarkers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeGalleryMarkerRepository(
    initial: GalleryMarkers = GalleryMarkers(),
) : GalleryMarkerRepository {
    val markers = MutableStateFlow(initial)

    override fun observeMarkers(): Flow<GalleryMarkers> = markers
}
