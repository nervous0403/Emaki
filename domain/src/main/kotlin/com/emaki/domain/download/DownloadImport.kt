package com.emaki.domain.download

import com.emaki.core.common.result.AppResult
import java.io.InputStream

/** Metadata extracted from archive entry names or an embedded `ComicInfo.xml`. */
data class ArchiveMetadata(
    val title: String? = null,
    val writer: String? = null,
    val genres: List<String> = emptyList(),
)

data class ArchiveImportLimits(
    val maxEntries: Int = ArchiveImportRules.MAX_ENTRIES,
    val maxEntryBytes: Long = ArchiveImportRules.MAX_ENTRY_BYTES,
    val maxTotalBytes: Long = ArchiveImportRules.MAX_TOTAL_BYTES,
) {
    init {
        require(maxEntries > 0) { "maxEntries must be > 0" }
        require(maxEntryBytes > 0) { "maxEntryBytes must be > 0" }
        require(maxTotalBytes > 0) { "maxTotalBytes must be > 0" }
    }
}

/**
 * Pure rules for safe zip/cbz import. O-06 decision: the first release supports zip and cbz
 * only; 7z/rar/cbr are rejected with an explicit unsupported-format error instead of pulling in
 * another decompression dependency.
 */
object ArchiveImportRules {
    const val MAX_ENTRIES = 2_000
    const val MAX_ENTRY_BYTES = 64L * 1024L * 1024L
    const val MAX_TOTAL_BYTES = 1024L * 1024L * 1024L
    const val DEFAULT_IMPORT_TITLE = "本地导入"
    const val LOCAL_GID_BASE = 10_000_000_000_000L
    const val LOCAL_TOKEN_PREFIX = "local_"
    const val COMIC_INFO_FILE = "ComicInfo.xml"

    val SUPPORTED_EXTENSIONS = setOf("zip", "cbz")
    val UNSUPPORTED_EXTENSIONS = setOf("7z", "rar", "cbr", "tar", "gz")
    val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif")

    private val JPEG_MAGIC = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val GIF_MAGIC = "GIF8".toByteArray(Charsets.US_ASCII)
    private val RIFF_MAGIC = "RIFF".toByteArray(Charsets.US_ASCII)
    private val WEBP_MAGIC = "WEBP".toByteArray(Charsets.US_ASCII)
    private val XML_ENTITIES = mapOf(
        "&amp;" to "&",
        "&lt;" to "<",
        "&gt;" to ">",
        "&quot;" to "\"",
        "&apos;" to "'",
    )

    fun extensionOf(fileName: String): String =
        stripPath(fileName).substringAfterLast('.', "").lowercase()

    fun isSupportedArchiveName(fileName: String): Boolean =
        extensionOf(fileName) in SUPPORTED_EXTENSIONS

    fun isUnsupportedArchiveName(fileName: String): Boolean =
        extensionOf(fileName) in UNSUPPORTED_EXTENSIONS

    fun isImageEntryName(entryName: String): Boolean =
        extensionOf(entryName) in IMAGE_EXTENSIONS

    fun isComicInfoEntry(entryName: String): Boolean =
        entryName.substringAfterLast('/').equals(COMIC_INFO_FILE, ignoreCase = true)

    /**
     * Rejects absolute paths, Windows drive letters/backslashes, NUL bytes, empty segments and
     * any `.`/`..` traversal segment so extracted entries can never escape the import directory.
     */
    fun isSafeEntryName(name: String): Boolean {
        if (name.isBlank()) return false
        if (name.indexOf('\u0000') >= 0) return false
        if (name.startsWith("/") || name.startsWith("\\")) return false
        if (name.contains('\\')) return false
        if (name.length >= 2 && name[1] == ':') return false
        val trimmed = name.trimEnd('/')
        if (trimmed.isEmpty()) return false
        val segments = trimmed.split('/')
        return segments.none { it.isEmpty() || it == "." || it == ".." }
    }

    /** Strict magic-byte sniffing; returns the normalized image extension or null when unknown. */
    fun detectImageExtension(bytes: ByteArray): String? = when {
        startsWith(bytes, JPEG_MAGIC) -> "jpg"
        startsWith(bytes, PNG_MAGIC) -> "png"
        startsWith(bytes, GIF_MAGIC) -> "gif"
        bytes.size >= 12 && startsWith(bytes, RIFF_MAGIC) &&
            bytes.copyOfRange(8, 12).contentEquals(WEBP_MAGIC) -> "webp"
        else -> null
    }

    /** Natural ordering so `page_2.jpg` sorts before `page_10.jpg`. */
    fun comparePageNames(left: String, right: String): Int {
        val a = stripPath(left)
        val b = stripPath(right)
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var endA = i
                while (endA < a.length && a[endA].isDigit()) endA += 1
                var endB = j
                while (endB < b.length && b[endB].isDigit()) endB += 1
                val numA = a.substring(i, endA).trimStart('0').ifEmpty { "0" }
                val numB = b.substring(j, endB).trimStart('0').ifEmpty { "0" }
                if (numA.length != numB.length) return numA.length - numB.length
                val compared = numA.compareTo(numB)
                if (compared != 0) return compared
                val digitCompared = (endA - i) - (endB - j)
                if (digitCompared != 0) return digitCompared
                i = endA
                j = endB
            } else {
                val compared = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (compared != 0) return compared
                i += 1
                j += 1
            }
        }
        return (a.length - i) - (b.length - j)
    }

    fun sortPageNames(names: List<String>): List<String> = names.sortedWith(::comparePageNames)

    fun titleFromFileName(fileName: String): String {
        val base = stripPath(fileName)
        val withoutExtension = if (base.contains('.')) base.substringBeforeLast('.') else base
        return withoutExtension.trim().ifEmpty { DEFAULT_IMPORT_TITLE }
    }

    /** Parent directory part of a stored path, supporting both `/` and `\\` separators. */
    fun parentDirectory(path: String?): String? {
        val value = path?.trim().orEmpty()
        if (value.isEmpty()) return null
        val index = maxOf(value.lastIndexOf('/'), value.lastIndexOf('\\'))
        if (index <= 0) return null
        return value.substring(0, index).takeIf { it.isNotBlank() }
    }

    fun parseComicInfo(xml: String?): ArchiveMetadata {
        if (xml.isNullOrBlank()) return ArchiveMetadata()
        val genres = tagValue(xml, "Genre")
            ?.split(',', ';')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        return ArchiveMetadata(
            title = tagValue(xml, "Title"),
            writer = tagValue(xml, "Writer"),
            genres = genres,
        )
    }

    private fun tagValue(xml: String, tag: String): String? {
        val pattern = Regex("<$tag(?:\\s[^>]*)?>(.*?)</$tag>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val raw = pattern.find(xml)?.groupValues?.getOrNull(1) ?: return null
        val withoutCdata = raw.replace("<![CDATA[", "").replace("]]>", "")
        var decoded = withoutCdata
        XML_ENTITIES.forEach { (entity, value) -> decoded = decoded.replace(entity, value) }
        return decoded.trim().takeIf { it.isNotEmpty() }
    }

    private fun stripPath(name: String): String =
        name.substringAfterLast('/').substringAfterLast('\\')

    private fun startsWith(bytes: ByteArray, prefix: ByteArray): Boolean {
        if (bytes.size < prefix.size) return false
        for (index in prefix.indices) {
            if (bytes[index] != prefix[index]) return false
        }
        return true
    }
}

data class DownloadImportedPage(
    val pageIndex: Int,
    val filePath: String,
    val sizeBytes: Long,
) {
    init {
        require(pageIndex >= 0) { "pageIndex must be >= 0" }
        require(filePath.isNotBlank()) { "filePath must not be blank" }
        require(sizeBytes >= 0) { "sizeBytes must be >= 0" }
    }
}

/** Already-extracted local pages persisted as a COMPLETED task in one repository write. */
data class DownloadImportRequest(
    val title: String,
    val titleJpn: String? = null,
    val uploader: String? = null,
    val tags: List<String> = emptyList(),
    val labelId: Long = DownloadLabelRules.DEFAULT_LABEL_ID,
    val pageCount: Int,
    val totalBytes: Long,
    val pages: List<DownloadImportedPage>,
    /** Source gallery gid for site archives; enables duplicate-import detection across restarts. */
    val sourceGid: Long? = null,
) {
    init {
        require(title.isNotBlank()) { "title must not be blank" }
        require(pageCount > 0) { "pageCount must be > 0" }
        require(totalBytes >= 0) { "totalBytes must be >= 0" }
        require(pages.isNotEmpty()) { "pages must not be empty" }
        require(sourceGid == null || sourceGid > 0) { "sourceGid must be > 0" }
    }
}

/**
 * Imports a local or downloaded zip/cbz archive into an offline-ready download task. Production
 * lives in `:download`; the importer extracts into a temporary directory, validates every entry
 * and only then moves the result into its final directory before persisting the task.
 */
interface DownloadArchiveImporter {
    suspend fun importArchive(displayName: String, openInput: () -> InputStream): AppResult<DownloadTask>

    /**
     * Same as [importArchive], additionally attaching the source gallery gid (duplicate-import
     * detection) and the chosen download label to the imported task.
     */
    suspend fun importArchiveWithOptions(
        displayName: String,
        openInput: () -> InputStream,
        sourceGid: Long? = null,
        labelId: Long? = null,
    ): AppResult<DownloadTask> = importArchive(displayName, openInput)
}
