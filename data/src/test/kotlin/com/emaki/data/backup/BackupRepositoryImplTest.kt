package com.emaki.data.backup

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppResult
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.BookmarkEntity
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.DownloadPageEntity
import com.emaki.core.database.entity.DownloadTaskEntity
import com.emaki.core.database.entity.FavoriteFolderEntity
import com.emaki.core.database.entity.FavoriteGalleryEntity
import com.emaki.core.database.entity.HistoryEntryEntity
import com.emaki.core.database.entity.SubscriptionEntity
import com.emaki.core.database.entity.UploaderBlockEntity
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.data.FakeClock
import com.emaki.data.inMemoryDatabase
import com.emaki.domain.maintenance.BackupError
import com.emaki.domain.maintenance.BackupImportOutcome
import com.emaki.domain.settings.AdvancedSettings
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.DownloadNamingRule
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.ReadingSettings
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class BackupRepositoryImplTest {
    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
    private lateinit var store: FakeSettingsRepository

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock()
        runBlocking {
            db.downloadDao().insertLabel(
                DownloadLabelEntity(
                    id = DownloadLabelEntity.DEFAULT_ID,
                    name = DownloadLabelEntity.DEFAULT_NAME,
                    isDefault = true,
                    sortOrder = 0,
                    createdAt = 0L,
                ),
            )
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun customizedSettings(): AppSettings = AppSettings(
        appearance = AppearanceSettings(themeMode = ThemeMode.INK),
        reading = ReadingSettings(cacheLimitMb = 512),
        download = DownloadSettings(
            concurrentTasks = 5,
            storageLocation = "content://authority/tree/primary%3AEmaki",
            namingRule = DownloadNamingRule.TITLE_AND_GID,
            defaultLabelId = 2L,
        ),
        network = NetworkSettings(site = SiteChoice.EXHENTAI, dohEnabled = true),
        advanced = AdvancedSettings(verboseNetworkLogging = true),
    )

    private fun seededRepository(settings: AppSettings = customizedSettings()): Pair<BackupRepositoryImpl, FakeSettingsRepository> {
        store = FakeSettingsRepository(settings)
        return BackupRepositoryImpl(db.backupDao(), store, clock) to store
    }

    private suspend fun seedAllMetadata() {
        db.downloadDao().insertLabel(
            DownloadLabelEntity(id = 2L, name = "画集", sortOrder = 1, createdAt = 10L),
        )
        db.historyDao().upsert(
            HistoryEntryEntity(
                gid = 2001L,
                token = "tok-h",
                title = "History gallery",
                category = "MANGA",
                readPage = 5,
                totalPages = 24,
                lastReadAt = 1_500L,
            ),
        )
        db.bookmarkDao().upsert(
            BookmarkEntity(
                gid = 2002L,
                token = "tok-b",
                title = "Bookmarked gallery",
                page = 3,
                note = "later",
                createdAt = 1_600L,
                updatedAt = 1_700L,
            ),
        )
        db.favoriteDao().upsertFolders(
            listOf(
                FavoriteFolderEntity(folderIndex = 0, name = "Favorites 0", galleryCount = 1, updatedAt = 100L),
                FavoriteFolderEntity(folderIndex = 3, name = "Best", galleryCount = 1, updatedAt = 100L),
            ),
        )
        db.favoriteDao().upsertGalleries(
            listOf(
                FavoriteGalleryEntity(
                    gid = 3001L,
                    token = "tok-f",
                    folderIndex = 3,
                    title = "Favorited gallery",
                    uploader = "artist",
                    pageCount = 18,
                    favoritedAt = 1_800L,
                    syncedAt = 1_900L,
                    pendingSync = true,
                ),
            ),
        )
        db.subscriptionDao().upsertAll(
            listOf(
                SubscriptionEntity(
                    namespace = "artist",
                    tag = "foo",
                    siteTagId = 77L,
                    name = "Foo",
                    weight = 2,
                    updatedAt = 2_000L,
                ),
            ),
        )
        db.uploaderBlockDao().upsert(
            UploaderBlockEntity(uploader = "spammer", reason = "noise", createdAt = 2_100L),
        )
        val taskId = db.downloadDao().enqueueTask(
            DownloadTaskEntity(
                gid = 4001L,
                token = "tok-d",
                title = "Downloaded gallery",
                category = "DOUJINSHI",
                pageCount = 2,
                totalBytes = 300L,
                labelId = 2L,
                status = "COMPLETED",
                sortOrder = 0,
                saveDir = "/files/downloads/task_1",
                createdAt = 3_000L,
                updatedAt = 3_100L,
                completedAt = 3_100L,
            ),
            listOf(
                DownloadPageEntity(
                    taskId = 0L,
                    pageIndex = 0,
                    imageUrl = "https://img/1.jpg",
                    status = "DONE",
                    updatedAt = 3_050L,
                ),
                DownloadPageEntity(
                    taskId = 0L,
                    pageIndex = 1,
                    imageUrl = "https://img/2.jpg",
                    status = "DONE",
                    updatedAt = 3_060L,
                ),
            ),
        )
        require(taskId > 0L)
        db.downloadDao().updatePage(
            taskId = taskId,
            pageIndex = 0,
            status = "DONE",
            filePath = "/files/downloads/task_1/page_0001.jpg",
            sizeBytes = 100L,
            errorMessage = null,
            updatedAt = 3_050L,
        )
        db.downloadDao().updatePage(
            taskId = taskId,
            pageIndex = 1,
            status = "DONE",
            filePath = "/files/downloads/task_1/page_0002.png",
            sizeBytes = 200L,
            errorMessage = null,
            updatedAt = 3_060L,
        )
    }

    @Test
    fun exportClearAllThenImportRestoresSettingsLabelsHistoryFavoritesAndDownloadMetadata() = runBlocking {
        val (repo, _) = seededRepository()
        seedAllMetadata()

        val payload = (repo.exportBackup() as AppResult.Success).value
        val root = Json.parseToJsonElement(payload) as JsonObject
        assertEquals("emaki.backup", (root["format"] as JsonPrimitive).content)
        assertEquals(1, (root["version"] as JsonPrimitive).content.toInt())
        assertTrue((root["checksum"] as JsonPrimitive).content.startsWith("sha256:"))
        assertNotNull(root["settings"])
        assertNotNull(root["data"])

        // Deliberately wipe everything (including settings), then restore from the export.
        db.maintenanceDao().clearAllData()
        store.reset(com.emaki.domain.settings.SettingsGroup.APPEARANCE)
        store.reset(com.emaki.domain.settings.SettingsGroup.READING)
        store.reset(com.emaki.domain.settings.SettingsGroup.DOWNLOAD)
        store.reset(com.emaki.domain.settings.SettingsGroup.NETWORK)
        store.reset(com.emaki.domain.settings.SettingsGroup.ADVANCED)
        assertEquals("默认", db.downloadDao().getLabels().single().name)

        val outcome = (repo.importBackup(payload) as AppResult.Success).value
        assertTrue(outcome is BackupImportOutcome.Imported)
        val summary = (outcome as BackupImportOutcome.Imported).summary
        assertTrue(summary.settingsRestored)
        assertEquals(1, summary.historyRestored)
        assertEquals(1, summary.bookmarksRestored)
        assertEquals(2, summary.favoriteFoldersRestored)
        assertEquals(1, summary.favoriteGalleriesRestored)
        assertEquals(1, summary.subscriptionsRestored)
        assertEquals(1, summary.uploaderBlocksRestored)
        assertEquals(1, summary.labelsRestored)
        assertEquals(1, summary.tasksRestored)
        assertEquals(2, summary.pagesRestored)

        assertEquals(customizedSettings(), store.current)
        assertEquals(listOf("默认", "画集"), db.downloadDao().getLabels().map { it.name })
        val history = db.historyDao().observeAll().first()
        assertEquals(2001L, history.single().gid)
        assertEquals(5, history.single().readPage)
        assertEquals("later", db.bookmarkDao().getByGidAndPage(2002L, 3)?.note)
        assertEquals("PRIMARY", db.bookmarkDao().getByGidAndPage(2002L, 3)?.color)
        assertEquals(listOf(0, 3), db.favoriteDao().getFolders().map { it.folderIndex })
        val gallery = db.favoriteDao().getByGidAndToken(3001L, "tok-f")
        assertNotNull(gallery)
        assertEquals(3, gallery!!.folderIndex)
        assertTrue(gallery.pendingSync)
        assertEquals("foo", db.subscriptionDao().observeAll().first().single().tag)
        assertTrue(db.uploaderBlockDao().isBlocked("spammer"))

        val task = db.downloadDao().getAllTasks().single()
        assertEquals(4001L, task.gid)
        assertEquals("Downloaded gallery", task.title)
        assertEquals("COMPLETED", task.status)
        assertEquals(2L, task.labelId)
        val pages = db.downloadDao().getPages(task.id)
        assertEquals(listOf(0, 1), pages.map { it.pageIndex })
        assertEquals(listOf("DONE", "DONE"), pages.map { it.status })
        assertEquals("/files/downloads/task_1/page_0002.png", pages[1].filePath)
        assertEquals(200L, pages[1].sizeBytes)
    }

    @Test
    fun exportedPayloadNeverContainsCookieUconfigOrNonMetadataKeys() = runBlocking {
        val (repo, _) = seededRepository()
        seedAllMetadata()

        val payload = (repo.exportBackup() as AppResult.Success).value
        val lower = payload.lowercase()
        assertFalse(lower.contains("cookie"))
        assertFalse(lower.contains("uconfig"))
        assertFalse(lower.contains("ipb_member_id"))
        assertFalse(lower.contains("ipb_pass_hash"))

        val root = Json.parseToJsonElement(payload) as JsonObject
        assertEquals(
            setOf("format", "version", "exportedAt", "checksum", "settings", "data"),
            root.keys,
        )
        val data = root["data"] as JsonObject
        assertEquals(
            setOf(
                "history",
                "bookmarks",
                "favoriteFolders",
                "favoriteGalleries",
                "subscriptions",
                "uploaderBlocks",
                "downloadLabels",
                "downloadTasks",
                "downloadPages",
            ),
            data.keys,
        )
        val settings = root["settings"] as JsonObject
        assertEquals(
            setOf("format", "version", "exportedAt", "appearance", "reading", "download", "network", "advanced"),
            settings.keys,
        )
    }

    @Test
    fun rejectsBlankMalformedTamperedAndFutureVersionPayloadsWithoutTouchingData() = runBlocking {
        val (repo, _) = seededRepository()
        seedAllMetadata()
        val payload = (repo.exportBackup() as AppResult.Success).value

        suspend fun reject(input: String): BackupError {
            val result = repo.importBackup(input)
            assertTrue(result is AppResult.Success)
            val outcome = (result as AppResult.Success).value
            assertTrue(outcome is BackupImportOutcome.Rejected)
            return (outcome as BackupImportOutcome.Rejected).error
        }

        assertEquals(BackupError.EMPTY, reject("   "))
        assertEquals(BackupError.MALFORMED, reject("not json at all"))
        assertEquals(BackupError.MALFORMED, reject("{\"format\":\"emaki.settings\",\"version\":1}"))
        // Version check runs before checksum verification so future files report the version.
        assertEquals(
            BackupError.UNSUPPORTED_VERSION,
            reject(payload.replace("\"version\": 1", "\"version\": 2")),
        )
        // Any byte change inside the payload invalidates the checksum.
        assertEquals(
            BackupError.CHECKSUM_MISMATCH,
            reject(payload.replace("Downloaded gallery", "Tampered gallery")),
        )

        // A well-formed checksum over invalid values is still rejected.
        val invalidValues = BackupCodec.encode(
            BackupSnapshot(
                downloadTasks = listOf(
                    DownloadTaskEntity(
                        id = 1L,
                        gid = 1L,
                        token = "t",
                        title = "bad status",
                        status = "NOT_A_STATUS",
                        createdAt = 1L,
                        updatedAt = 1L,
                    ),
                ),
            ),
            clock.nowEpochMillis(),
        )
        assertEquals(BackupError.INVALID_VALUES, reject(invalidValues))

        // Structural checksum-valid payload with neither settings nor data.
        val bare = buildJsonObject {
            put("format", "emaki.backup")
            put("version", 1)
            put("exportedAt", clock.nowEpochMillis())
        }
        val checksum = "sha256:" + MessageDigest.getInstance("SHA-256")
            .digest(bare.toString().toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> (byte.toInt() and 0xFF).toString(16).padStart(2, '0') }
        val bareRoot = JsonObject(bare + ("checksum" to JsonPrimitive(checksum))).toString()
        assertEquals(BackupError.NO_DATA, reject(bareRoot))

        // None of the rejected imports changed anything.
        assertEquals(customizedSettings(), store.current)
        assertEquals(2001L, db.historyDao().observeAll().first().single().gid)
        assertNull(db.downloadDao().getAllTasks().firstOrNull { it.title == "bad status" })
    }

    @Test
    fun mergeImportKeepsExistingLocalTasksAndOverwritesMetadataRows() = runBlocking {
        val (repo, _) = seededRepository()
        seedAllMetadata()
        val payload = (repo.exportBackup() as AppResult.Success).value

        // Local changes after the backup: same task keeps local title/status; history row replaced;
        // extra local rows not present in the backup stay untouched.
        val task = db.downloadDao().getAllTasks().single()
        db.downloadDao().updateTask(task.copy(title = "Local renamed title", status = "PAUSED"))
        db.historyDao().upsert(
            HistoryEntryEntity(gid = 2001L, title = "Locally edited history", readPage = 1, lastReadAt = 5_000L),
        )
        db.historyDao().upsert(
            HistoryEntryEntity(gid = 9999L, title = "Only local", readPage = 2, lastReadAt = 6_000L),
        )
        db.bookmarkDao().upsert(
            BookmarkEntity(gid = 2002L, title = "Locally edited bookmark", page = 3, createdAt = 1L, updatedAt = 2L),
        )

        val outcome = (repo.importBackup(payload) as AppResult.Success).value
        val summary = (outcome as BackupImportOutcome.Imported).summary
        // The existing task was left authoritative: not counted as restored and not modified.
        assertEquals(0, summary.tasksRestored)
        assertEquals(0, summary.pagesRestored)
        val keptTask = db.downloadDao().getTask(task.id)!!
        assertEquals("Local renamed title", keptTask.title)
        assertEquals("PAUSED", keptTask.status)
        assertEquals(2, db.downloadDao().getPages(task.id).count { it.status == "DONE" })

        // Metadata tables merge with backup rows winning by primary key.
        val historyByGid = db.historyDao().observeAll().first().associateBy { it.gid }
        assertEquals("History gallery", historyByGid.getValue(2001L).title)
        assertEquals(5, historyByGid.getValue(2001L).readPage)
        assertNotNull("local-only rows stay", historyByGid[9999L])
        assertEquals("Bookmarked gallery", db.bookmarkDao().getByGidAndPage(2002L, 3)!!.title)
        assertEquals(3, db.bookmarkDao().getByGidAndPage(2002L, 3)!!.page)
        assertEquals(1, db.bookmarkDao().observeCount().first())
    }

    @Test
    fun importNormalizesGalleriesPointingAtMissingFoldersToFolderZero() = runBlocking {
        val (repo, _) = seededRepository(AppSettings())
        val snapshot = BackupSnapshot(
            favoriteGalleries = listOf(
                FavoriteGalleryEntity(
                    gid = 7L,
                    token = "tok",
                    folderIndex = 7,
                    title = "Orphan folder gallery",
                    syncedAt = 1L,
                ),
            ),
            downloadLabels = listOf(
                DownloadLabelEntity(id = 9L, name = "Docs", sortOrder = 5, createdAt = 3L),
            ),
            downloadTasks = listOf(
                DownloadTaskEntity(
                    id = 50L,
                    gid = 70L,
                    token = "tok-t",
                    title = "Task with remapped label",
                    labelId = 9L,
                    status = "COMPLETED",
                    createdAt = 1L,
                    updatedAt = 2L,
                    completedAt = 2L,
                ),
            ),
            downloadPages = listOf(
                DownloadPageEntity(
                    id = 500L,
                    taskId = 50L,
                    pageIndex = 0,
                    status = "DONE",
                    filePath = "/files/downloads/task_50/page_0001.jpg",
                    sizeBytes = 12L,
                    updatedAt = 2L,
                ),
            ),
        )
        val payload = BackupCodec.encode(snapshot, clock.nowEpochMillis())

        val outcome = (repo.importBackup(payload) as AppResult.Success).value
        assertTrue(outcome is BackupImportOutcome.Imported)

        val folders = db.favoriteDao().getFolders()
        assertEquals(listOf(0), folders.map { it.folderIndex })
        assertEquals(0, db.favoriteDao().getByGidAndToken(7L, "tok")!!.folderIndex)

        val labels = db.downloadDao().getLabels()
        assertTrue(labels.any { it.name == "Docs" && it.id == 9L })
        val task = db.downloadDao().getAllTasks().single()
        assertEquals(9L, task.labelId)
        assertEquals(50L, task.id)
        assertEquals(2L, task.completedAt)
        val page = db.downloadDao().getPages(task.id).single()
        assertEquals(0, page.pageIndex)
        assertEquals("DONE", page.status)
    }
}
