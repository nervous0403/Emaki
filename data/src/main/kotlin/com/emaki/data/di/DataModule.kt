package com.emaki.data.di

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Build
import com.emaki.core.common.connectivity.ConnectivityChecker
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.network.AndroidKeystoreCookieCipher
import com.emaki.core.network.CookieCipher
import com.emaki.core.network.CookieStore
import com.emaki.core.network.ImageHttpClient
import com.emaki.core.network.NetworkLogSink
import com.emaki.core.network.SiteContext
import com.emaki.core.network.SiteCookiePolicy
import com.emaki.core.preferences.AppPreferencesStore
import com.emaki.data.backup.BackupRepositoryImpl
import com.emaki.data.maintenance.AndroidSafTreeStore
import com.emaki.data.maintenance.DownloadMigrationRepositoryImpl
import com.emaki.data.maintenance.LocalStorageManager
import com.emaki.data.reader.AndroidAnimatedPageDecoder
import com.emaki.data.reader.AndroidPageDecoder
import com.emaki.data.reader.DiskPageCacheImpl
import com.emaki.data.reader.MemoryPageCache
import com.emaki.data.reader.OfflineFirstReaderPageSource
import com.emaki.data.reader.PageBytesFetcherImpl
import com.emaki.data.reader.ReaderPageContentDecoder
import com.emaki.data.reader.ReaderPageLoaderImpl
import com.emaki.data.reader.ReaderThumbnailLoaderImpl
import com.emaki.data.reader.RemoteOriginalImageLoader
import com.emaki.data.reader.RemoteReaderPageSource
import com.emaki.data.remote.ArchiveRemoteClientImpl
import com.emaki.data.remote.SiteContentSource
import com.emaki.data.repository.AccountRepositoryImpl
import com.emaki.data.repository.BookmarksRepositoryImpl
import com.emaki.data.repository.DailyEventRepositoryImpl
import com.emaki.data.repository.DiagnosticsPackageRepositoryImpl
import com.emaki.data.repository.DownloadRepositoryImpl
import com.emaki.data.repository.FavoritesRepositoryImpl
import com.emaki.data.repository.GalleryCommentsRepositoryImpl
import com.emaki.data.repository.GalleryMarkerRepositoryImpl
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
import com.emaki.data.tag.TagTranslationRepositoryImpl
import com.emaki.data.update.AppUpdateRepositoryImpl
import com.emaki.domain.settings.ReadingDefaults
import com.emaki.domain.update.AppUpdateRepository
import com.emaki.domain.account.AccountRepository
import com.emaki.domain.download.ArchiveDownloadController
import com.emaki.domain.download.ArchiveRemoteClient
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.diagnostics.DiagnosticsPackageRepository
import com.emaki.domain.event.DailyEventNotifier
import com.emaki.domain.event.DailyEventRepository
import com.emaki.domain.gallery.GalleryCommentsRepository
import com.emaki.domain.gallery.GalleryMarkerRepository
import com.emaki.domain.gallery.GalleryRepository
import com.emaki.domain.library.BookmarksRepository
import com.emaki.domain.library.FavoritesRepository
import com.emaki.domain.library.HistoryRepository
import com.emaki.domain.library.ReadingProgressRecorder
import com.emaki.domain.library.SubscriptionsRepository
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
import com.emaki.domain.reader.ReaderPageSource
import com.emaki.domain.reader.ReaderThumbnailLoader
import com.emaki.domain.search.SearchRepository
import com.emaki.domain.settings.SettingsRepository
import com.emaki.domain.settings.SettingsTransferRepository
import com.emaki.domain.tag.TagTranslationRepository
import com.emaki.domain.toplist.TopListRepository
import com.emaki.domain.library.UploaderBlockRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import java.io.File
import java.time.ZoneId
import javax.inject.Singleton

/** Production Hilt graph for the data layer: storage, network, repositories and app-wide helpers. */
@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun provideClock(): Clock = SystemClock

    @Provides
    @Singleton
    fun provideZoneId(): ZoneId = ZoneId.systemDefault()

    @Provides
    @Singleton
    fun provideConnectivityChecker(@ApplicationContext context: Context): ConnectivityChecker =
        AndroidConnectivityChecker(context)

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): EmakiDatabase =
        EmakiDatabase.create(context)

    @Provides
    @Singleton
    fun providePreferencesStore(@ApplicationContext context: Context): AppPreferencesStore =
        AppPreferencesStore.create(context)

    @Provides
    @Singleton
    fun provideCookieCipher(): CookieCipher = AndroidKeystoreCookieCipher()

    @Provides
    @Singleton
    fun provideCookieStore(
        @ApplicationContext context: Context,
        cipher: CookieCipher,
        clock: Clock,
    ): CookieStore = CookieStore(
        file = File(context.applicationContext.filesDir, COOKIE_FILE_NAME),
        cipher = cipher,
        clock = clock,
        policy = SiteCookiePolicy.Default,
    )

    /**
     * Live network stack: site/image/DoH clients, DNS/Hosts/proxy/image-source policy and
     * diagnostics. Site defaults to E-Hentai until [SiteSettingsCoordinator] applies persisted
     * network settings on app start.
     */
    @Provides
    @Singleton
    fun provideSiteNetworkRuntime(
        cookieStore: CookieStore,
        connectivity: ConnectivityChecker,
        clock: Clock,
    ): SiteNetworkRuntime = SiteNetworkRuntime(
        cookieStore = cookieStore,
        connectivity = connectivity,
        clock = clock,
        logSink = NetworkLogSink { line -> android.util.Log.d("EmakiNetwork", line) },
    )

    @Provides
    @Singleton
    fun provideSiteContext(runtime: SiteNetworkRuntime): SiteContext = runtime.siteContext

    @Provides
    @Singleton
    fun provideSiteSettingsCoordinator(
        runtime: SiteNetworkRuntime,
        settingsRepository: SettingsRepository,
    ): SiteSettingsCoordinator = SiteSettingsCoordinator(
        runtime = runtime,
        settingsRepository = settingsRepository,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    @Provides
    @Singleton
    fun provideSiteContentSource(runtime: SiteNetworkRuntime): SiteContentSource = runtime.siteContentSource

    @Provides
    @Singleton
    fun provideArchiveRemoteClient(runtime: SiteNetworkRuntime): ArchiveRemoteClient =
        ArchiveRemoteClientImpl(runtime.siteContentSource)

    @Provides
    @Singleton
    fun provideSettingsRepository(
        store: AppPreferencesStore,
        @ApplicationContext context: Context,
    ): SettingsRepository {
        val configuration = context.applicationContext.resources.configuration
        val wideScreen = ReadingDefaults.isWideScreen(
            smallestScreenWidthDp = configuration.smallestScreenWidthDp,
            screenWidthDp = configuration.screenWidthDp,
        )
        return SettingsRepositoryImpl(store, ReadingDefaults.forDevice(wideScreen))
    }

    @Provides
    @Singleton
    fun provideAppUpdateRepository(runtime: SiteNetworkRuntime): AppUpdateRepository =
        AppUpdateRepositoryImpl(clientProvider = runtime::updateHttpClient)

    @Provides
    @Singleton
    fun provideSettingsTransferRepository(
        settingsRepository: SettingsRepository,
        clock: Clock,
    ): SettingsTransferRepository = SettingsTransferRepositoryImpl(
        settingsRepository = settingsRepository,
        clock = clock,
    )

    @Provides
    @Singleton
    fun provideNetworkDiagnosticsRepository(runtime: SiteNetworkRuntime): NetworkDiagnosticsRepository =
        NetworkDiagnosticsRepositoryImpl(runtime)

    @Provides
    @Singleton
    fun provideDiagnosticsPackageRepository(
        @ApplicationContext context: Context,
        diagnosticsRepository: NetworkDiagnosticsRepository,
        clock: Clock,
    ): DiagnosticsPackageRepository {
        val packageInfo = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
        val versionName = packageInfo?.versionName ?: "unknown"
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo?.longVersionCode ?: 0L
        } else {
            @Suppress("DEPRECATION")
            (packageInfo?.versionCode ?: 0).toLong()
        }
        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return DiagnosticsPackageRepositoryImpl(
            diagnosticsRepository = diagnosticsRepository,
            clock = clock,
            appVersionName = versionName,
            appVersionCode = versionCode,
            buildType = if (debuggable) "debug" else "release",
            sdkInt = Build.VERSION.SDK_INT,
        )
    }

    @Provides
    @Singleton
    fun provideDailyEventNotifier(): DailyEventNotifier = DailyEventNotifier()

    @Provides
    @Singleton
    fun provideTagTranslationRepository(
        @ApplicationContext context: Context,
    ): TagTranslationRepository = TagTranslationRepositoryImpl(context)

    @Provides
    @Singleton
    fun provideDailyEventRepository(
        source: SiteContentSource,
        notifier: DailyEventNotifier,
    ): DailyEventRepository = DailyEventRepositoryImpl(
        source = source,
        notifier = notifier,
    )

    @Provides
    @Singleton
    fun provideGalleryRepository(
        source: SiteContentSource,
        database: EmakiDatabase,
        clock: Clock,
        dailyEvents: DailyEventNotifier,
    ): GalleryRepository = GalleryRepositoryImpl(
        source = source,
        summaryDao = database.gallerySummaryDao(),
        detailDao = database.galleryDetailDao(),
        clock = clock,
        blockedUploaders = { database.uploaderBlockDao().getAllUploaders().toSet() },
        dailyEvents = dailyEvents,
    )

    @Provides
    @Singleton
    fun provideGalleryCommentsRepository(source: SiteContentSource): GalleryCommentsRepository =
        GalleryCommentsRepositoryImpl(source)

    @Provides
    @Singleton
    fun provideSearchRepository(
        source: SiteContentSource,
        database: EmakiDatabase,
        clock: Clock,
    ): SearchRepository = SearchRepositoryImpl(
        source = source,
        searchHistoryDao = database.searchHistoryDao(),
        tagDefinitionDao = database.tagDefinitionDao(),
        quickSearchDao = database.quickSearchDao(),
        clock = clock,
        blockedUploaders = { database.uploaderBlockDao().getAllUploaders().toSet() },
    )

    @Provides
    @Singleton
    fun provideFavoritesRepository(
        source: SiteContentSource,
        database: EmakiDatabase,
        clock: Clock,
    ): FavoritesRepository = FavoritesRepositoryImpl(
        source = source,
        favoriteDao = database.favoriteDao(),
        clock = clock,
    )

    @Provides
    @Singleton
    fun provideGalleryMarkerRepository(database: EmakiDatabase): GalleryMarkerRepository =
        GalleryMarkerRepositoryImpl(
            favoriteDao = database.favoriteDao(),
            detailDao = database.galleryDetailDao(),
            downloadDao = database.downloadDao(),
            historyDao = database.historyDao(),
        )

    @Provides
    @Singleton
    fun provideSubscriptionsRepository(
        source: SiteContentSource,
        database: EmakiDatabase,
        clock: Clock,
    ): SubscriptionsRepository = SubscriptionsRepositoryImpl(
        source = source,
        subscriptionDao = database.subscriptionDao(),
        summaryDao = database.gallerySummaryDao(),
        clock = clock,
    )

    @Provides
    @Singleton
    fun provideTopListRepository(
        source: SiteContentSource,
        database: EmakiDatabase,
        clock: Clock,
    ): TopListRepository = TopListRepositoryImpl(
        source = source,
        summaryDao = database.gallerySummaryDao(),
        clock = clock,
    )

    @Provides
    @Singleton
    fun provideAccountRepository(
        @ApplicationContext context: Context,
        siteContext: SiteContext,
        connectivity: ConnectivityChecker,
    ): AccountRepository = AccountRepositoryImpl(
        siteContext = siteContext,
        connectivity = connectivity,
        usernameFile = File(context.applicationContext.filesDir, ACCOUNT_USERNAME_FILE_NAME),
    )

    @Provides
    @Singleton
    fun provideHistoryRepository(
        database: EmakiDatabase,
        clock: Clock,
    ): HistoryRepository = HistoryRepositoryImpl(
        historyDao = database.historyDao(),
        clock = clock,
    )

    @Provides
    @Singleton
    fun provideBookmarksRepository(database: EmakiDatabase): BookmarksRepository =
        BookmarksRepositoryImpl(bookmarkDao = database.bookmarkDao())

    @Provides
    @Singleton
    fun provideUploaderBlockRepository(
        database: EmakiDatabase,
        clock: Clock,
    ): UploaderBlockRepository = UploaderBlockRepositoryImpl(
        uploaderBlockDao = database.uploaderBlockDao(),
        clock = clock,
    )

    @Provides
    @Singleton
    fun provideDownloadRepository(
        database: EmakiDatabase,
        clock: Clock,
        settingsRepository: SettingsRepository,
        @ApplicationContext context: Context,
    ): DownloadRepository = DownloadRepositoryImpl(
        downloadDao = database.downloadDao(),
        clock = clock,
        configuredDefaultLabelId = { settingsRepository.download.first().defaultLabelId },
        rejectionRecorder = { rejection ->
            android.util.Log.w(
                "EmakiDownload",
                "Rejected ${rejection.scope} transition task=${rejection.taskId} " +
                    "page=${rejection.pageIndex} from=${rejection.from} event=${rejection.event} " +
                    "reason=${rejection.reason}: ${rejection.detail}",
            )
        },
        storageRoot = File(context.applicationContext.filesDir, DOWNLOAD_DIR_NAME),
    )

    @Provides
    @Singleton
    fun provideMaintenanceRepository(
        database: EmakiDatabase,
        clock: Clock,
        @ApplicationContext context: Context,
        archiveDownloadController: ArchiveDownloadController,
    ): MaintenanceRepository = MaintenanceRepositoryImpl(
        maintenanceDao = database.maintenanceDao(),
        clock = clock,
        storageManager = LocalStorageManager(
            downloadsDir = File(context.applicationContext.filesDir, DOWNLOAD_DIR_NAME),
            cacheDir = context.applicationContext.cacheDir,
            databaseFiles = {
                val dbFile = context.applicationContext.getDatabasePath(EmakiDatabase.NAME)
                listOf(dbFile, File("${dbFile.path}-wal"), File("${dbFile.path}-shm"))
            },
            apkFile = { context.applicationContext.applicationInfo.sourceDir?.let(::File) },
            hasActiveArchive = { archiveDownloadController.tasks.value.any { it.status.isActive } },
        ),
    )

    @Provides
    @Singleton
    fun provideBackupRepository(
        database: EmakiDatabase,
        settingsRepository: SettingsRepository,
        clock: Clock,
    ): BackupRepository = BackupRepositoryImpl(
        backupDao = database.backupDao(),
        settingsRepository = settingsRepository,
        clock = clock,
    )

    @Provides
    @Singleton
    fun provideSafTreeStore(@ApplicationContext context: Context): SafTreeStore =
        AndroidSafTreeStore(context)

    @Provides
    @Singleton
    fun provideDownloadMigrationRepository(
        database: EmakiDatabase,
        settingsRepository: SettingsRepository,
        safTreeStore: SafTreeStore,
    ): DownloadMigrationRepository = DownloadMigrationRepositoryImpl(
        database = database,
        settingsRepository = settingsRepository,
        treeStore = safTreeStore,
    )

    @Provides
    @Singleton
    fun provideReadingProgressRecorder(
        historyRepository: HistoryRepository,
    ): ReadingProgressRecorder = ReadingProgressRecorderImpl(
        historyRepository = historyRepository,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    @Provides
    @Singleton
    fun provideImageHttpClient(runtime: SiteNetworkRuntime): ImageHttpClient = runtime.imageHttpClient

    @Provides
    @Singleton
    fun provideReaderPageSource(
        galleryRepository: GalleryRepository,
        source: SiteContentSource,
        downloadRepository: DownloadRepository,
    ): ReaderPageSource = OfflineFirstReaderPageSource(
        remoteSource = RemoteReaderPageSource(
            galleryRepository = galleryRepository,
            source = source,
        ),
        downloadRepository = downloadRepository,
    )

    @Provides
    @Singleton
    fun providePageBytesFetcher(imageHttpClient: ImageHttpClient): PageBytesFetcher =
        PageBytesFetcherImpl(imageHttpClient = imageHttpClient)

    @Provides
    @Singleton
    fun provideReaderOriginalImageLoader(
        source: ReaderPageSource,
        bytesFetcher: PageBytesFetcher,
        imageHttpClient: ImageHttpClient,
    ): ReaderOriginalImageLoader = RemoteOriginalImageLoader(
        pageSource = source,
        bytesFetcher = bytesFetcher,
        imageHttpClient = imageHttpClient,
    )

    @Provides
    @Singleton
    fun providePageDecoder(): PageDecoder<Bitmap> = AndroidPageDecoder()

    @Provides
    @Singleton
    fun provideAnimatedPageDecoder(): AnimatedPageDecoder<Drawable> = AndroidAnimatedPageDecoder()

    @Provides
    @Singleton
    fun provideReaderPageContentDecoder(
        pageDecoder: PageDecoder<Bitmap>,
        animatedPageDecoder: AnimatedPageDecoder<Drawable>,
    ): PageDecoder<ReaderPageContent<Bitmap, Drawable>> = ReaderPageContentDecoder(
        staticDecoder = pageDecoder,
        animatedDecoder = animatedPageDecoder,
    )

    @Provides
    @Singleton
    fun providePageMemoryCache(): PageCache<ReaderPageContent<Bitmap, Drawable>> =
        MemoryPageCache(
            maxBytes = READER_MEMORY_CACHE_BYTES,
            onEvict = { _, page ->
                (page.image as? ReaderPageContent.Animated)?.animation?.release()
            },
        )

    @Provides
    @Singleton
    fun providePageDiskCache(
        @ApplicationContext context: Context,
        clock: Clock,
    ): PageDiskCache = DiskPageCacheImpl(
        directory = File(context.cacheDir, READER_CACHE_DIR_NAME),
        maxBytes = DiskPageCacheImpl.DEFAULT_MAX_BYTES,
        clock = clock,
    )

    @Provides
    @Singleton
    fun provideReaderPageLoader(
        source: ReaderPageSource,
        bytesFetcher: PageBytesFetcher,
        decoder: PageDecoder<ReaderPageContent<Bitmap, Drawable>>,
        memoryCache: PageCache<ReaderPageContent<Bitmap, Drawable>>,
        diskCache: PageDiskCache,
    ): ReaderPageLoader<ReaderPageContent<Bitmap, Drawable>> = ReaderPageLoaderImpl(
        source = source,
        bytesFetcher = bytesFetcher,
        decoder = decoder,
        memoryCache = memoryCache,
        diskCache = diskCache,
    )

    @Provides
    @Singleton
    fun provideReaderThumbnailLoader(
        source: ReaderPageSource,
        bytesFetcher: PageBytesFetcher,
        pageDecoder: PageDecoder<Bitmap>,
        diskCache: PageDiskCache,
    ): ReaderThumbnailLoader<Bitmap> = ReaderThumbnailLoaderImpl(
        source = source,
        bytesFetcher = bytesFetcher,
        decoder = pageDecoder,
        diskCache = diskCache,
    )

    private const val COOKIE_FILE_NAME = "cookies.bin"
    private const val ACCOUNT_USERNAME_FILE_NAME = "account_username.txt"
    private const val READER_CACHE_DIR_NAME = "reader_pages"
    private const val DOWNLOAD_DIR_NAME = "downloads"
    private const val READER_MEMORY_CACHE_BYTES = 64L * 1024 * 1024
}
