package com.emaki.app

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import com.emaki.app.lock.BiometricAppLockAuthenticator
import com.emaki.core.common.connectivity.ConnectivityChecker
import com.emaki.data.backup.BackupRepositoryImpl
import com.emaki.data.maintenance.AndroidSafTreeStore
import com.emaki.data.maintenance.DownloadMigrationRepositoryImpl
import com.emaki.data.reader.OfflineFirstReaderPageSource
import com.emaki.data.reader.RemoteOriginalImageLoader
import com.emaki.data.reader.RemoteReaderPageSource
import com.emaki.data.remote.ArchiveRemoteClientImpl
import com.emaki.data.repository.AccountRepositoryImpl
import com.emaki.data.repository.BookmarksRepositoryImpl
import com.emaki.data.repository.DailyEventRepositoryImpl
import com.emaki.data.repository.DiagnosticsPackageRepositoryImpl
import com.emaki.data.repository.DownloadRepositoryImpl
import com.emaki.data.repository.FavoritesRepositoryImpl
import com.emaki.data.repository.GalleryRepositoryImpl
import com.emaki.data.repository.HistoryRepositoryImpl
import com.emaki.data.repository.MaintenanceRepositoryImpl
import com.emaki.data.repository.NetworkDiagnosticsRepositoryImpl
import com.emaki.data.repository.ReadingProgressRecorderImpl
import com.emaki.data.repository.SearchRepositoryImpl
import com.emaki.data.repository.SubscriptionsRepositoryImpl
import com.emaki.data.repository.TopListRepositoryImpl
import com.emaki.data.repository.UploaderBlockRepositoryImpl
import com.emaki.data.settings.SettingsRepositoryImpl
import com.emaki.data.settings.SettingsTransferRepositoryImpl
import com.emaki.data.support.AndroidConnectivityChecker
import com.emaki.data.support.SiteNetworkRuntime
import com.emaki.data.support.SiteSettingsCoordinator
import com.emaki.domain.account.AccountRepository
import com.emaki.domain.diagnostics.DiagnosticsPackageRepository
import com.emaki.domain.download.ArchiveDownloadController
import com.emaki.domain.download.ArchiveRemoteClient
import com.emaki.domain.download.DiskSpaceProbe
import com.emaki.domain.download.DownloadArchiveImporter
import com.emaki.domain.download.DownloadController
import com.emaki.domain.download.DownloadRepository
import com.emaki.download.AndroidDiskSpaceProbe
import com.emaki.download.AndroidDownloadNetworkMonitor
import com.emaki.download.AndroidDownloadServiceLauncher
import com.emaki.download.ArchiveDownloadImporter
import com.emaki.download.ArchiveDownloadWorkflow
import com.emaki.download.DownloadControllerImpl
import com.emaki.download.DownloadEngine
import com.emaki.download.DownloadNetworkMonitor
import com.emaki.download.DownloadNotifications
import com.emaki.download.DownloadPageStorage
import com.emaki.download.DownloadRestartScheduler
import com.emaki.download.DownloadServiceLauncher
import com.emaki.download.LocalDownloadPageStorage
import com.emaki.download.WorkManagerDownloadRestartScheduler
import com.emaki.domain.event.DailyEventNotifier
import com.emaki.domain.event.DailyEventRepository
import com.emaki.domain.gallery.GalleryRepository
import com.emaki.domain.library.BookmarksRepository
import com.emaki.domain.library.FavoritesRepository
import com.emaki.domain.library.HistoryRepository
import com.emaki.domain.library.ReadingProgressRecorder
import com.emaki.domain.library.SubscriptionsRepository
import com.emaki.domain.library.UploaderBlockRepository
import com.emaki.domain.maintenance.BackupRepository
import com.emaki.domain.maintenance.DownloadMigrationRepository
import com.emaki.domain.maintenance.MaintenanceRepository
import com.emaki.domain.maintenance.SafTreeStore
import com.emaki.domain.network.NetworkDiagnosticsRepository
import com.emaki.domain.reader.AnimatedPageDecoder
import com.emaki.domain.reader.PageBytesFetcher
import com.emaki.domain.reader.PageCache
import com.emaki.domain.reader.PageDecoder
import com.emaki.domain.reader.PageDiskCache
import com.emaki.domain.reader.ReaderOriginalImageLoader
import com.emaki.domain.reader.ReaderPageContent
import com.emaki.domain.reader.ReaderPageLoader
import com.emaki.domain.reader.ReaderThumbnailLoader
import com.emaki.domain.reader.ReaderPageSource
import com.emaki.domain.search.SearchRepository
import com.emaki.domain.security.AppLockAuthenticator
import com.emaki.domain.settings.SettingsRepository
import com.emaki.domain.settings.SettingsTransferRepository
import com.emaki.domain.toplist.TopListRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.inject.Inject

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class DataInjectionTest {
    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var galleryRepository: GalleryRepository

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var searchRepository: SearchRepository

    @Inject
    lateinit var accountRepository: AccountRepository

    @Inject
    lateinit var dailyEventRepository: DailyEventRepository

    @Inject
    lateinit var dailyEventNotifier: DailyEventNotifier

    @Inject
    lateinit var favoritesRepository: FavoritesRepository

    @Inject
    lateinit var subscriptionsRepository: SubscriptionsRepository

    @Inject
    lateinit var topListRepository: TopListRepository

    @Inject
    lateinit var historyRepository: HistoryRepository

    @Inject
    lateinit var bookmarksRepository: BookmarksRepository

    @Inject
    lateinit var downloadRepository: DownloadRepository

    @Inject
    lateinit var maintenanceRepository: MaintenanceRepository

    @Inject
    lateinit var uploaderBlockRepository: UploaderBlockRepository

    @Inject
    lateinit var readingProgressRecorder: ReadingProgressRecorder

    @Inject
    lateinit var connectivityChecker: ConnectivityChecker

    @Inject
    lateinit var appLockAuthenticator: AppLockAuthenticator

    @Inject
    lateinit var siteSettingsCoordinator: SiteSettingsCoordinator

    @Inject
    lateinit var siteNetworkRuntime: SiteNetworkRuntime

    @Inject
    lateinit var networkDiagnosticsRepository: NetworkDiagnosticsRepository

    @Inject
    lateinit var diagnosticsPackageRepository: DiagnosticsPackageRepository

    @Inject
    lateinit var settingsTransferRepository: SettingsTransferRepository

    @Inject
    lateinit var readerPageSource: ReaderPageSource

    @Inject
    lateinit var pageBytesFetcher: PageBytesFetcher

    @Inject
    lateinit var readerOriginalImageLoader: ReaderOriginalImageLoader

    @Inject
    lateinit var pageDecoder: PageDecoder<Bitmap>

    @Inject
    lateinit var animatedPageDecoder: AnimatedPageDecoder<Drawable>

    @Inject
    lateinit var readerPageContentDecoder: PageDecoder<ReaderPageContent<Bitmap, Drawable>>

    @Inject
    lateinit var pageMemoryCache: PageCache<ReaderPageContent<Bitmap, Drawable>>

    @Inject
    lateinit var pageDiskCache: PageDiskCache

    @Inject
    lateinit var readerPageLoader: ReaderPageLoader<ReaderPageContent<Bitmap, Drawable>>

    @Inject
    lateinit var readerThumbnailLoader: ReaderThumbnailLoader<Bitmap>

    @Inject
    lateinit var downloadController: DownloadController

    @Inject
    lateinit var downloadEngine: DownloadEngine

    @Inject
    lateinit var downloadNotifications: DownloadNotifications

    @Inject
    lateinit var downloadRestartScheduler: DownloadRestartScheduler

    @Inject
    lateinit var downloadNetworkMonitor: DownloadNetworkMonitor

    @Inject
    lateinit var downloadServiceLauncher: DownloadServiceLauncher

    @Inject
    lateinit var downloadPageStorage: DownloadPageStorage

    @Inject
    lateinit var downloadArchiveImporter: DownloadArchiveImporter

    @Inject
    lateinit var archiveRemoteClient: ArchiveRemoteClient

    @Inject
    lateinit var archiveDownloadWorkflow: ArchiveDownloadWorkflow

    @Inject
    lateinit var archiveDownloadController: ArchiveDownloadController

    @Inject
    lateinit var diskSpaceProbe: DiskSpaceProbe

    @Inject
    lateinit var backupRepository: BackupRepository

    @Inject
    lateinit var downloadMigrationRepository: DownloadMigrationRepository

    @Inject
    lateinit var safTreeStore: SafTreeStore

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun productionGraphProvidesCoreRepositoriesAndAppServices() {
        assertTrue(galleryRepository is GalleryRepositoryImpl)
        assertTrue(settingsRepository is SettingsRepositoryImpl)
        assertTrue(searchRepository is SearchRepositoryImpl)
        assertTrue(accountRepository is AccountRepositoryImpl)
        assertTrue(dailyEventRepository is DailyEventRepositoryImpl)
        assertNotNull(dailyEventNotifier)
        assertTrue(favoritesRepository is FavoritesRepositoryImpl)
        assertTrue(subscriptionsRepository is SubscriptionsRepositoryImpl)
        assertTrue(topListRepository is TopListRepositoryImpl)
        assertTrue(historyRepository is HistoryRepositoryImpl)
        assertTrue(bookmarksRepository is BookmarksRepositoryImpl)
        assertTrue(downloadRepository is DownloadRepositoryImpl)
        assertTrue(maintenanceRepository is MaintenanceRepositoryImpl)
        assertTrue(uploaderBlockRepository is UploaderBlockRepositoryImpl)
        assertTrue(readingProgressRecorder is ReadingProgressRecorderImpl)
        assertTrue(connectivityChecker is AndroidConnectivityChecker)
        assertTrue(appLockAuthenticator is BiometricAppLockAuthenticator)
        assertTrue(siteSettingsCoordinator is SiteSettingsCoordinator)
        assertTrue(siteNetworkRuntime is SiteNetworkRuntime)
        assertTrue(networkDiagnosticsRepository is NetworkDiagnosticsRepositoryImpl)
        assertTrue(diagnosticsPackageRepository is DiagnosticsPackageRepositoryImpl)
        assertTrue(settingsTransferRepository is SettingsTransferRepositoryImpl)
        assertTrue(readerPageSource is OfflineFirstReaderPageSource)
        assertNotNull(pageBytesFetcher)
        assertTrue(readerOriginalImageLoader is RemoteOriginalImageLoader)
        assertNotNull(pageDecoder)
        assertNotNull(animatedPageDecoder)
        assertNotNull(readerPageContentDecoder)
        assertNotNull(pageMemoryCache)
        assertNotNull(pageDiskCache)
        assertNotNull(readerPageLoader)
        assertNotNull(readerThumbnailLoader)
        assertTrue(downloadController is DownloadControllerImpl)
        assertNotNull(downloadEngine)
        assertNotNull(downloadNotifications)
        assertTrue(downloadRestartScheduler is WorkManagerDownloadRestartScheduler)
        assertTrue(downloadNetworkMonitor is AndroidDownloadNetworkMonitor)
        assertTrue(downloadServiceLauncher is AndroidDownloadServiceLauncher)
        assertTrue(downloadPageStorage is LocalDownloadPageStorage)
        assertTrue(downloadArchiveImporter is ArchiveDownloadImporter)
        assertTrue(archiveRemoteClient is ArchiveRemoteClientImpl)
        assertTrue(archiveDownloadWorkflow is ArchiveDownloadWorkflow)
        assertTrue(archiveDownloadController is ArchiveDownloadWorkflow)
        assertTrue(diskSpaceProbe is AndroidDiskSpaceProbe)
        assertTrue(backupRepository is BackupRepositoryImpl)
        assertTrue(downloadMigrationRepository is DownloadMigrationRepositoryImpl)
        assertTrue(safTreeStore is AndroidSafTreeStore)
    }
}
