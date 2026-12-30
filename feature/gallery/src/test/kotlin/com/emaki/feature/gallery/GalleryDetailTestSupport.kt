package com.emaki.feature.gallery

import com.emaki.core.common.time.Clock
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeArchiveDownloadController
import com.emaki.core.testing.FakeBookmarksRepository
import com.emaki.core.testing.FakeDownloadController
import com.emaki.core.testing.FakeDownloadRepository
import com.emaki.core.testing.FakeFavoritesRepository
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.core.testing.FakeSubscriptionsRepository
import com.emaki.core.testing.FakeUploaderBlockRepository
import com.emaki.domain.settings.SettingsRepository
import com.emaki.domain.tag.EmptyTagTranslationRepository
import com.emaki.domain.tag.TagTranslationRepository

internal const val DETAIL_TEST_NOW = 1_700_000_000_000L

internal fun createDetailViewModel(
    galleryRepository: FakeGalleryRepository = FakeGalleryRepository(),
    downloadRepository: FakeDownloadRepository = FakeDownloadRepository(),
    downloadController: FakeDownloadController = FakeDownloadController(),
    archiveDownloadController: FakeArchiveDownloadController = FakeArchiveDownloadController(),
    favoritesRepository: FakeFavoritesRepository = FakeFavoritesRepository(),
    accountRepository: FakeAccountRepository = FakeAccountRepository(),
    uploaderBlockRepository: FakeUploaderBlockRepository = FakeUploaderBlockRepository(),
    bookmarksRepository: FakeBookmarksRepository = FakeBookmarksRepository(),
    subscriptionsRepository: FakeSubscriptionsRepository = FakeSubscriptionsRepository(),
    tagTranslationRepository: TagTranslationRepository = EmptyTagTranslationRepository,
    clock: Clock = object : Clock {
        override fun nowEpochMillis(): Long = DETAIL_TEST_NOW
    },
    settingsRepository: SettingsRepository = FakeSettingsRepository(),
): GalleryDetailViewModel = GalleryDetailViewModel(
    galleryRepository = galleryRepository,
    downloadRepository = downloadRepository,
    downloadController = downloadController,
    archiveDownloadController = archiveDownloadController,
    favoritesRepository = favoritesRepository,
    accountRepository = accountRepository,
    uploaderBlockRepository = uploaderBlockRepository,
    bookmarksRepository = bookmarksRepository,
    subscriptionsRepository = subscriptionsRepository,
    tagTranslationRepository = tagTranslationRepository,
    clock = clock,
    settingsRepository = settingsRepository,
)
