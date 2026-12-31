package com.emaki.data.backup

import com.emaki.core.database.entity.BookmarkEntity
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.DownloadPageEntity
import com.emaki.core.database.entity.DownloadPageStatus
import com.emaki.core.database.entity.DownloadTaskEntity
import com.emaki.core.database.entity.DownloadTaskStatus
import com.emaki.core.database.entity.FavoriteFolderEntity
import com.emaki.core.database.entity.FavoriteGalleryEntity
import com.emaki.core.database.entity.HistoryEntryEntity
import com.emaki.core.database.entity.SubscriptionEntity
import com.emaki.core.database.entity.UploaderBlockEntity
import com.emaki.data.settings.SettingsTransferCodec
import com.emaki.data.settings.TransferDecodeResult
import com.emaki.domain.maintenance.BackupError
import com.emaki.domain.maintenance.BackupFormat
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.AdvancedSettings
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.ReadingSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import com.emaki.domain.settings.SettingsTransferError
import java.security.MessageDigest

internal data class BackupSnapshot(
    val settings: AppSettings = AppSettings(),
    val history: List<HistoryEntryEntity> = emptyList(),
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val favoriteFolders: List<FavoriteFolderEntity> = emptyList(),
    val favoriteGalleries: List<FavoriteGalleryEntity> = emptyList(),
    val subscriptions: List<SubscriptionEntity> = emptyList(),
    val uploaderBlocks: List<UploaderBlockEntity> = emptyList(),
    val downloadLabels: List<DownloadLabelEntity> = emptyList(),
    val downloadTasks: List<DownloadTaskEntity> = emptyList(),
    val downloadPages: List<DownloadPageEntity> = emptyList(),
)

internal sealed interface BackupDecodeResult {
    data class Parsed(val snapshot: BackupSnapshot, val hasSettings: Boolean) : BackupDecodeResult

    data class Rejected(val error: BackupError) : BackupDecodeResult
}

private class InvalidBackupValue : Exception()

/**
 * Versioned full-backup JSON codec. The root carries `format`, `version`, `exportedAt`, a
 * `checksum` (SHA-256 of the canonical root without the checksum field) plus `settings` (the
 * E7-02 settings transfer payload) and `data` (user metadata + download metadata). Cookies,
 * uconfig and page files are never part of the model, so they cannot leak into an export.
 */
internal object BackupCodec {
    private const val CHECKSUM_FIELD = "checksum"
    private val pretty = Json { prettyPrint = true }

    fun encode(snapshot: BackupSnapshot, exportedAtMillis: Long): String {
        val settingsElement = Json.parseToJsonElement(
            SettingsTransferCodec.encode(snapshot.settings, exportedAtMillis),
        )
        val payload = buildJsonObject {
            put("format", BackupFormat.ID)
            put("version", BackupFormat.CURRENT_VERSION)
            put("exportedAt", exportedAtMillis)
            put("settings", settingsElement)
            put("data", encodeData(snapshot))
        }
        val checksum = checksumOf(payload)
        val root = JsonObject(payload + (CHECKSUM_FIELD to JsonPrimitive(BackupFormat.CHECKSUM_PREFIX + checksum)))
        return pretty.encodeToString(JsonElement.serializer(), root)
    }

    fun decode(payload: String): BackupDecodeResult {
        val trimmed = payload.trim()
        if (trimmed.isEmpty()) return BackupDecodeResult.Rejected(BackupError.EMPTY)
        val root = try {
            Json.parseToJsonElement(trimmed)
        } catch (_: Exception) {
            return BackupDecodeResult.Rejected(BackupError.MALFORMED)
        }
        val obj = root as? JsonObject ?: return BackupDecodeResult.Rejected(BackupError.MALFORMED)
        val format = obj.stringOrNull("format")
            ?: return BackupDecodeResult.Rejected(BackupError.MALFORMED)
        if (format != BackupFormat.ID) return BackupDecodeResult.Rejected(BackupError.MALFORMED)
        val version = obj.nonStringPrimitive("version")?.longOrNull
            ?: return BackupDecodeResult.Rejected(BackupError.MALFORMED)
        if (version < 1L) return BackupDecodeResult.Rejected(BackupError.MALFORMED)
        if (version > BackupFormat.CURRENT_VERSION) {
            return BackupDecodeResult.Rejected(BackupError.UNSUPPORTED_VERSION)
        }
        val checksum = obj.stringOrNull(CHECKSUM_FIELD)
            ?: return BackupDecodeResult.Rejected(BackupError.MALFORMED)
        val withoutChecksum = JsonObject(obj - CHECKSUM_FIELD)
        val expected = BackupFormat.CHECKSUM_PREFIX + checksumOf(withoutChecksum)
        if (checksum != expected) return BackupDecodeResult.Rejected(BackupError.CHECKSUM_MISMATCH)

        return try {
            val settingsElement = obj.groupOrNull("settings")
            val dataElement = obj.groupOrNull("data")
            if (settingsElement == null && dataElement == null) {
                return BackupDecodeResult.Rejected(BackupError.NO_DATA)
            }
            val settings = settingsElement?.let(::decodeSettings)
            val data = dataElement?.let(::decodeData) ?: DecodedData()
            BackupDecodeResult.Parsed(
                snapshot = BackupSnapshot(
                    settings = settings ?: AppSettings(),
                    history = data.history,
                    bookmarks = data.bookmarks,
                    favoriteFolders = data.favoriteFolders,
                    favoriteGalleries = data.favoriteGalleries,
                    subscriptions = data.subscriptions,
                    uploaderBlocks = data.uploaderBlocks,
                    downloadLabels = data.downloadLabels,
                    downloadTasks = data.downloadTasks,
                    downloadPages = data.downloadPages,
                ),
                hasSettings = settings != null,
            )
        } catch (_: InvalidBackupVersion) {
            BackupDecodeResult.Rejected(BackupError.UNSUPPORTED_VERSION)
        } catch (_: InvalidBackupValue) {
            BackupDecodeResult.Rejected(BackupError.INVALID_VALUES)
        } catch (_: IllegalArgumentException) {
            BackupDecodeResult.Rejected(BackupError.INVALID_VALUES)
        }
    }

    private fun checksumOf(element: JsonElement): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(element.toString().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte ->
            (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
    }

    private fun decodeSettings(element: JsonElement): AppSettings? {
        val obj = element as? JsonObject ?: throw InvalidBackupValue()
        return when (val decoded = SettingsTransferCodec.decode(obj.toString())) {
            is TransferDecodeResult.Rejected -> throw when (decoded.error) {
                SettingsTransferError.UNSUPPORTED_VERSION -> InvalidBackupVersion()
                else -> InvalidBackupValue()
            }
            is TransferDecodeResult.Parsed -> AppSettings(
                appearance = decoded.appearance ?: AppearanceSettings(),
                reading = decoded.reading ?: ReadingSettings(),
                download = decoded.download ?: DownloadSettings(),
                network = decoded.network ?: NetworkSettings(),
                advanced = decoded.advanced ?: AdvancedSettings(),
            )
        }
    }

    private class InvalidBackupVersion : Exception()

    // ---- Encode ----

    private fun encodeData(snapshot: BackupSnapshot): JsonElement = buildJsonObject {
        put("history", JsonArray(snapshot.history.map(::encodeHistory)))
        put("bookmarks", JsonArray(snapshot.bookmarks.map(::encodeBookmark)))
        put("favoriteFolders", JsonArray(snapshot.favoriteFolders.map(::encodeFavoriteFolder)))
        put("favoriteGalleries", JsonArray(snapshot.favoriteGalleries.map(::encodeFavoriteGallery)))
        put("subscriptions", JsonArray(snapshot.subscriptions.map(::encodeSubscription)))
        put("uploaderBlocks", JsonArray(snapshot.uploaderBlocks.map(::encodeUploaderBlock)))
        put("downloadLabels", JsonArray(snapshot.downloadLabels.map(::encodeDownloadLabel)))
        put("downloadTasks", JsonArray(snapshot.downloadTasks.map(::encodeDownloadTask)))
        put("downloadPages", JsonArray(snapshot.downloadPages.map(::encodeDownloadPage)))
    }

    private fun encodeHistory(entity: HistoryEntryEntity): JsonElement = buildJsonObject {
        put("gid", entity.gid)
        put("token", entity.token)
        put("title", entity.title)
        put("titleJpn", entity.titleJpn)
        put("category", entity.category)
        put("uploader", entity.uploader)
        put("postedAt", entity.postedAt)
        put("thumbUrl", entity.thumbUrl)
        put("rating", entity.rating)
        put("language", entity.language)
        put("readPage", entity.readPage)
        put("totalPages", entity.totalPages)
        put("lastReadAt", entity.lastReadAt)
    }

    private fun encodeBookmark(entity: BookmarkEntity): JsonElement = buildJsonObject {
        put("gid", entity.gid)
        put("token", entity.token)
        put("title", entity.title)
        put("titleJpn", entity.titleJpn)
        put("category", entity.category)
        put("uploader", entity.uploader)
        put("postedAt", entity.postedAt)
        put("thumbUrl", entity.thumbUrl)
        put("rating", entity.rating)
        put("language", entity.language)
        put("page", entity.page)
        put("note", entity.note)
        put("color", entity.color)
        put("createdAt", entity.createdAt)
        put("updatedAt", entity.updatedAt)
    }

    private fun encodeFavoriteFolder(entity: FavoriteFolderEntity): JsonElement = buildJsonObject {
        put("folderIndex", entity.folderIndex)
        put("name", entity.name)
        put("galleryCount", entity.galleryCount)
        put("updatedAt", entity.updatedAt)
    }

    private fun encodeFavoriteGallery(entity: FavoriteGalleryEntity): JsonElement = buildJsonObject {
        put("gid", entity.gid)
        put("token", entity.token)
        put("folderIndex", entity.folderIndex)
        put("title", entity.title)
        put("titleJpn", entity.titleJpn)
        put("category", entity.category)
        put("uploader", entity.uploader)
        put("postedAt", entity.postedAt)
        put("thumbUrl", entity.thumbUrl)
        put("pageCount", entity.pageCount)
        put("rating", entity.rating)
        put("tagsJson", entity.tagsJson)
        put("favoritedAt", entity.favoritedAt)
        put("syncedAt", entity.syncedAt)
        put("pendingSync", entity.pendingSync)
    }

    private fun encodeSubscription(entity: SubscriptionEntity): JsonElement = buildJsonObject {
        put("namespace", entity.namespace)
        put("tag", entity.tag)
        put("siteTagId", entity.siteTagId)
        put("name", entity.name)
        put("weight", entity.weight)
        put("color", entity.color)
        put("updatedAt", entity.updatedAt)
    }

    private fun encodeUploaderBlock(entity: UploaderBlockEntity): JsonElement = buildJsonObject {
        put("uploader", entity.uploader)
        put("reason", entity.reason)
        put("createdAt", entity.createdAt)
    }

    private fun encodeDownloadLabel(entity: DownloadLabelEntity): JsonElement = buildJsonObject {
        put("id", entity.id)
        put("name", entity.name)
        put("isDefault", entity.isDefault)
        put("sortOrder", entity.sortOrder)
        put("createdAt", entity.createdAt)
    }

    private fun encodeDownloadTask(entity: DownloadTaskEntity): JsonElement = buildJsonObject {
        put("id", entity.id)
        put("gid", entity.gid)
        put("token", entity.token)
        put("title", entity.title)
        put("titleJpn", entity.titleJpn)
        put("category", entity.category)
        put("uploader", entity.uploader)
        put("thumbUrl", entity.thumbUrl)
        put("tagsJson", entity.tagsJson)
        put("pageCount", entity.pageCount)
        put("totalBytes", entity.totalBytes)
        put("labelId", entity.labelId)
        put("labelIdsJson", entity.labelIdsJson)
        put("status", entity.status)
        put("sortOrder", entity.sortOrder)
        put("saveDir", entity.saveDir)
        put("errorMessage", entity.errorMessage)
        put("retryCount", entity.retryCount)
        put("createdAt", entity.createdAt)
        put("updatedAt", entity.updatedAt)
        put("completedAt", entity.completedAt)
        put("sourceGid", entity.sourceGid)
    }

    private fun encodeDownloadPage(entity: DownloadPageEntity): JsonElement = buildJsonObject {
        put("id", entity.id)
        put("taskId", entity.taskId)
        put("pageIndex", entity.pageIndex)
        put("pageUrl", entity.pageUrl)
        put("imageUrl", entity.imageUrl)
        put("filePath", entity.filePath)
        put("status", entity.status)
        put("sizeBytes", entity.sizeBytes)
        put("errorMessage", entity.errorMessage)
        put("attemptCount", entity.attemptCount)
        put("updatedAt", entity.updatedAt)
    }

    // ---- Decode ----

    private class DecodedData(
        val history: List<HistoryEntryEntity> = emptyList(),
        val bookmarks: List<BookmarkEntity> = emptyList(),
        val favoriteFolders: List<FavoriteFolderEntity> = emptyList(),
        val favoriteGalleries: List<FavoriteGalleryEntity> = emptyList(),
        val subscriptions: List<SubscriptionEntity> = emptyList(),
        val uploaderBlocks: List<UploaderBlockEntity> = emptyList(),
        val downloadLabels: List<DownloadLabelEntity> = emptyList(),
        val downloadTasks: List<DownloadTaskEntity> = emptyList(),
        val downloadPages: List<DownloadPageEntity> = emptyList(),
    )

    private fun decodeData(obj: JsonObject): DecodedData {
        val tasks = obj.objectList("downloadTasks").map(::decodeDownloadTask)
        val taskIds = tasks.map { it.id }.toSet()
        val pages = obj.objectList("downloadPages").map(::decodeDownloadPage)
        val orphanPage = pages.any { it.taskId !in taskIds }
        if (orphanPage) throw InvalidBackupValue()
        return DecodedData(
            history = obj.objectList("history").map(::decodeHistory),
            bookmarks = obj.objectList("bookmarks").map(::decodeBookmark),
            favoriteFolders = obj.objectList("favoriteFolders").map(::decodeFavoriteFolder),
            favoriteGalleries = obj.objectList("favoriteGalleries").map(::decodeFavoriteGallery),
            subscriptions = obj.objectList("subscriptions").map(::decodeSubscription),
            uploaderBlocks = obj.objectList("uploaderBlocks").map(::decodeUploaderBlock),
            downloadLabels = obj.objectList("downloadLabels").map(::decodeDownloadLabel),
            downloadTasks = tasks,
            downloadPages = pages,
        )
    }

    private fun decodeHistory(obj: JsonObject): HistoryEntryEntity = HistoryEntryEntity(
        gid = obj.reqLong("gid"),
        token = obj.stringOrNull("token"),
        title = obj.stringOrNull("title"),
        titleJpn = obj.stringOrNull("titleJpn"),
        category = obj.stringOrDefault("category", "UNKNOWN"),
        uploader = obj.stringOrNull("uploader"),
        postedAt = obj.stringOrNull("postedAt"),
        thumbUrl = obj.stringOrNull("thumbUrl"),
        rating = obj.doubleOrNull("rating"),
        language = obj.stringOrNull("language"),
        readPage = obj.intOrDefault("readPage", 0),
        totalPages = obj.intOrDefault("totalPages", 0),
        lastReadAt = obj.reqLong("lastReadAt"),
    )

    private fun decodeBookmark(obj: JsonObject): BookmarkEntity = BookmarkEntity(
        gid = obj.reqLong("gid"),
        token = obj.stringOrNull("token"),
        title = obj.stringOrNull("title"),
        titleJpn = obj.stringOrNull("titleJpn"),
        category = obj.stringOrDefault("category", "UNKNOWN"),
        uploader = obj.stringOrNull("uploader"),
        postedAt = obj.stringOrNull("postedAt"),
        thumbUrl = obj.stringOrNull("thumbUrl"),
        rating = obj.doubleOrNull("rating"),
        language = obj.stringOrNull("language"),
        page = obj.intOrDefault("page", 1).coerceAtLeast(1),
        note = obj.stringOrNull("note"),
        color = obj.stringOrDefault("color", "PRIMARY"),
        createdAt = obj.reqLong("createdAt"),
        updatedAt = obj.reqLong("updatedAt"),
    )

    private fun decodeFavoriteFolder(obj: JsonObject): FavoriteFolderEntity = FavoriteFolderEntity(
        folderIndex = obj.reqInt("folderIndex"),
        name = obj.reqString("name"),
        galleryCount = obj.intOrDefault("galleryCount", 0),
        updatedAt = obj.longOrDefault("updatedAt", 0L),
    )

    private fun decodeFavoriteGallery(obj: JsonObject): FavoriteGalleryEntity = FavoriteGalleryEntity(
        gid = obj.reqLong("gid"),
        token = obj.reqString("token"),
        folderIndex = obj.intOrDefault("folderIndex", 0),
        title = obj.reqString("title"),
        titleJpn = obj.stringOrNull("titleJpn"),
        category = obj.stringOrDefault("category", "UNKNOWN"),
        uploader = obj.stringOrNull("uploader"),
        postedAt = obj.stringOrNull("postedAt"),
        thumbUrl = obj.stringOrNull("thumbUrl"),
        pageCount = obj.optInt("pageCount"),
        rating = obj.doubleOrNull("rating"),
        tagsJson = obj.stringOrNull("tagsJson"),
        favoritedAt = obj.optLong("favoritedAt"),
        syncedAt = obj.longOrDefault("syncedAt", 0L),
        pendingSync = obj.boolOrDefault("pendingSync", false),
    )

    private fun decodeSubscription(obj: JsonObject): SubscriptionEntity = SubscriptionEntity(
        namespace = obj.stringOrDefault("namespace", ""),
        tag = obj.reqString("tag"),
        siteTagId = obj.optLong("siteTagId"),
        name = obj.stringOrDefault("name", obj.reqString("tag")),
        weight = obj.intOrDefault("weight", 0),
        color = obj.stringOrNull("color"),
        updatedAt = obj.longOrDefault("updatedAt", 0L),
    )

    private fun decodeUploaderBlock(obj: JsonObject): UploaderBlockEntity = UploaderBlockEntity(
        uploader = obj.reqString("uploader"),
        reason = obj.stringOrNull("reason"),
        createdAt = obj.longOrDefault("createdAt", 0L),
    )

    private fun decodeDownloadLabel(obj: JsonObject): DownloadLabelEntity {
        val id = obj.reqLong("id")
        if (id < 0L) throw InvalidBackupValue()
        return DownloadLabelEntity(
            id = id,
            name = obj.reqString("name"),
            isDefault = obj.boolOrDefault("isDefault", false),
            sortOrder = obj.intOrDefault("sortOrder", 0),
            createdAt = obj.longOrDefault("createdAt", 0L),
        )
    }

    private fun decodeDownloadTask(obj: JsonObject): DownloadTaskEntity {
        val id = obj.reqLong("id")
        val gid = obj.reqLong("gid")
        val labelId = obj.longOrDefault("labelId", DownloadLabelEntity.DEFAULT_ID)
        if (id <= 0L || gid <= 0L || labelId <= 0L) throw InvalidBackupValue()
        val pageCount = obj.intOrDefault("pageCount", 0)
        if (pageCount < 0) throw InvalidBackupValue()
        val status = obj.reqString("status")
        if (status !in TASK_STATUSES) throw InvalidBackupValue()
        val retryCount = obj.intOrDefault("retryCount", 0)
        if (retryCount < 0) throw InvalidBackupValue()
        return DownloadTaskEntity(
            id = id,
            gid = gid,
            token = obj.reqString("token"),
            title = obj.reqString("title"),
            titleJpn = obj.stringOrNull("titleJpn"),
            category = obj.stringOrDefault("category", "UNKNOWN"),
            uploader = obj.stringOrNull("uploader"),
            thumbUrl = obj.stringOrNull("thumbUrl"),
            tagsJson = obj.stringOrNull("tagsJson"),
            pageCount = pageCount,
            totalBytes = obj.optLong("totalBytes"),
            labelId = labelId,
            labelIdsJson = obj.stringOrNull("labelIdsJson"),
            status = status,
            sortOrder = obj.intOrDefault("sortOrder", 0),
            saveDir = obj.stringOrNull("saveDir"),
            errorMessage = obj.stringOrNull("errorMessage"),
            retryCount = retryCount,
            createdAt = obj.longOrDefault("createdAt", 0L),
            updatedAt = obj.longOrDefault("updatedAt", 0L),
            completedAt = obj.optLong("completedAt"),
            sourceGid = obj.optLong("sourceGid"),
        )
    }

    private fun decodeDownloadPage(obj: JsonObject): DownloadPageEntity {
        val id = obj.reqLong("id")
        val taskId = obj.reqLong("taskId")
        val pageIndex = obj.reqInt("pageIndex")
        if (id <= 0L || taskId <= 0L || pageIndex < 0) throw InvalidBackupValue()
        val status = obj.reqString("status")
        if (status !in PAGE_STATUSES) throw InvalidBackupValue()
        val attemptCount = obj.intOrDefault("attemptCount", 0)
        if (attemptCount < 0) throw InvalidBackupValue()
        return DownloadPageEntity(
            id = id,
            taskId = taskId,
            pageIndex = pageIndex,
            pageUrl = obj.stringOrNull("pageUrl"),
            imageUrl = obj.stringOrNull("imageUrl"),
            filePath = obj.stringOrNull("filePath"),
            status = status,
            sizeBytes = obj.optLong("sizeBytes"),
            errorMessage = obj.stringOrNull("errorMessage"),
            attemptCount = attemptCount,
            updatedAt = obj.longOrDefault("updatedAt", 0L),
        )
    }

    private val TASK_STATUSES = setOf(
        DownloadTaskStatus.QUEUED,
        DownloadTaskStatus.RESOLVING,
        DownloadTaskStatus.DOWNLOADING,
        DownloadTaskStatus.PAUSED,
        DownloadTaskStatus.COMPLETED,
        DownloadTaskStatus.FAILED,
        DownloadTaskStatus.CANCELED,
    )

    private val PAGE_STATUSES = setOf(
        DownloadPageStatus.PENDING,
        DownloadPageStatus.DOWNLOADING,
        DownloadPageStatus.DONE,
        DownloadPageStatus.FAILED,
    )

    // ---- JSON helpers ----

    private fun JsonObject.groupOrNull(key: String): JsonObject? = when (val element = this[key]) {
        null, is JsonNull -> null
        is JsonObject -> element
        else -> throw InvalidBackupValue()
    }

    private fun JsonObject.objectList(key: String): List<JsonObject> {
        val element = this[key] ?: return emptyList()
        if (element is JsonNull) return emptyList()
        val array = element as? JsonArray ?: throw InvalidBackupValue()
        return array.map { it as? JsonObject ?: throw InvalidBackupValue() }
    }

    private fun JsonObject.stringOrNull(key: String): String? = when (val element = this[key]) {
        null, is JsonNull -> null
        is JsonPrimitive -> if (element.isString) element.content else throw InvalidBackupValue()
        else -> throw InvalidBackupValue()
    }

    private fun JsonObject.reqString(key: String): String =
        stringOrNull(key) ?: throw InvalidBackupValue()

    private fun JsonObject.stringOrDefault(key: String, default: String): String =
        stringOrNull(key) ?: default

    private fun JsonObject.nonStringPrimitive(key: String): JsonPrimitive? =
        (this[key] as? JsonPrimitive)?.also { if (it.isString) throw InvalidBackupValue() }

    private fun JsonObject.reqLong(key: String): Long =
        nonStringPrimitive(key)?.longOrNull ?: throw InvalidBackupValue()

    private fun JsonObject.optLong(key: String): Long? = when (val element = this[key]) {
        null, is JsonNull -> null
        is JsonPrimitive -> {
            if (element.isString) throw InvalidBackupValue()
            element.longOrNull ?: throw InvalidBackupValue()
        }
        else -> throw InvalidBackupValue()
    }

    private fun JsonObject.longOrDefault(key: String, default: Long): Long = optLong(key) ?: default

    private fun JsonObject.reqInt(key: String): Int =
        nonStringPrimitive(key)?.intOrNull ?: throw InvalidBackupValue()

    private fun JsonObject.optInt(key: String): Int? = when (val element = this[key]) {
        null, is JsonNull -> null
        is JsonPrimitive -> {
            if (element.isString) throw InvalidBackupValue()
            element.intOrNull ?: throw InvalidBackupValue()
        }
        else -> throw InvalidBackupValue()
    }

    private fun JsonObject.intOrDefault(key: String, default: Int): Int = optInt(key) ?: default

    private fun JsonObject.doubleOrNull(key: String): Double? = when (val element = this[key]) {
        null, is JsonNull -> null
        is JsonPrimitive -> {
            if (element.isString) throw InvalidBackupValue()
            element.doubleOrNull ?: throw InvalidBackupValue()
        }
        else -> throw InvalidBackupValue()
    }

    private fun JsonObject.boolOrDefault(key: String, default: Boolean): Boolean = when (val element = this[key]) {
        null, is JsonNull -> default
        is JsonPrimitive -> {
            if (element.isString) throw InvalidBackupValue()
            element.booleanOrNull ?: throw InvalidBackupValue()
        }
        else -> throw InvalidBackupValue()
    }
}
