package com.emaki.download.di

import android.content.Context
import com.emaki.core.common.time.Clock
import com.emaki.domain.download.ArchiveDownloadController
import com.emaki.domain.download.ArchiveRemoteClient
import com.emaki.domain.download.DiskSpaceProbe
import com.emaki.domain.download.DownloadArchiveImporter
import com.emaki.domain.download.DownloadController
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.reader.PageBytesFetcher
import com.emaki.domain.reader.ReaderPageSource
import com.emaki.domain.settings.SettingsRepository
import com.emaki.download.AndroidDiskSpaceProbe
import com.emaki.download.AndroidDownloadNetworkMonitor
import com.emaki.download.AndroidDownloadServiceLauncher
import com.emaki.download.AndroidDownloadWakeLock
import com.emaki.download.ArchiveDownloadImporter
import com.emaki.download.ArchiveDownloadNotifications
import com.emaki.download.ArchiveDownloadWorkflow
import com.emaki.download.DownloadControllerImpl
import com.emaki.download.DownloadEngine
import com.emaki.download.DownloadNetworkMonitor
import com.emaki.download.DownloadNotifications
import com.emaki.download.DownloadPageStorage
import com.emaki.download.DownloadRestartScheduler
import com.emaki.download.DownloadServiceLauncher
import com.emaki.download.DownloadWakeLock
import com.emaki.download.LocalDownloadPageStorage
import com.emaki.download.WorkManagerDownloadRestartScheduler
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

/** Production bindings for the download foreground service and queue engine. */
@Module
@InstallIn(SingletonComponent::class)
object DownloadModule {
    @Provides
    @Singleton
    fun provideDownloadPageStorage(@ApplicationContext context: Context): DownloadPageStorage =
        LocalDownloadPageStorage(File(context.applicationContext.filesDir, DOWNLOAD_DIR_NAME))

    @Provides
    @Singleton
    fun provideDownloadNetworkMonitor(@ApplicationContext context: Context): DownloadNetworkMonitor =
        AndroidDownloadNetworkMonitor(context)

    @Provides
    @Singleton
    fun provideDownloadWakeLock(@ApplicationContext context: Context): DownloadWakeLock =
        AndroidDownloadWakeLock(context)

    @Provides
    @Singleton
    fun provideDownloadNotifications(@ApplicationContext context: Context): DownloadNotifications =
        DownloadNotifications(context.applicationContext)

    @Provides
    @Singleton
    fun provideDownloadRestartScheduler(@ApplicationContext context: Context): DownloadRestartScheduler =
        WorkManagerDownloadRestartScheduler(context)

    @Provides
    @Singleton
    fun provideDownloadServiceLauncher(@ApplicationContext context: Context): DownloadServiceLauncher =
        AndroidDownloadServiceLauncher(context)

    @Provides
    @Singleton
    fun provideDownloadEngine(
        repository: DownloadRepository,
        pageSource: ReaderPageSource,
        bytesFetcher: PageBytesFetcher,
        pageStorage: DownloadPageStorage,
        settingsRepository: SettingsRepository,
        networkMonitor: DownloadNetworkMonitor,
    ): DownloadEngine = DownloadEngine(
        repository = repository,
        pageSource = pageSource,
        bytesFetcher = bytesFetcher,
        pageStorage = pageStorage,
        settingsRepository = settingsRepository,
        networkMonitor = networkMonitor,
    )

    @Provides
    @Singleton
    fun provideDownloadController(
        engine: DownloadEngine,
        launcher: DownloadServiceLauncher,
    ): DownloadController = DownloadControllerImpl(engine = engine, launcher = launcher)

    @Provides
    @Singleton
    fun provideDownloadArchiveImporter(
        repository: DownloadRepository,
        @ApplicationContext context: Context,
    ): DownloadArchiveImporter = ArchiveDownloadImporter(
        repository = repository,
        rootDir = File(context.applicationContext.filesDir, DOWNLOAD_DIR_NAME),
    )

    @Provides
    @Singleton
    fun provideDiskSpaceProbe(): DiskSpaceProbe = AndroidDiskSpaceProbe()

    @Provides
    @Singleton
    fun provideArchiveDownloadWorkflow(
        repository: DownloadRepository,
        importer: DownloadArchiveImporter,
        remoteClient: ArchiveRemoteClient,
        diskSpaceProbe: DiskSpaceProbe,
        clock: Clock,
        @ApplicationContext context: Context,
    ): ArchiveDownloadWorkflow = ArchiveDownloadWorkflow(
        repository = repository,
        importer = importer,
        remoteClient = remoteClient,
        diskSpaceProbe = diskSpaceProbe,
        rootDir = File(context.applicationContext.filesDir, DOWNLOAD_DIR_NAME),
        clock = clock,
        notifier = ArchiveDownloadNotifications(context.applicationContext),
    )

    @Provides
    @Singleton
    fun provideArchiveDownloadController(workflow: ArchiveDownloadWorkflow): ArchiveDownloadController =
        workflow

    private const val DOWNLOAD_DIR_NAME = "downloads"
}
