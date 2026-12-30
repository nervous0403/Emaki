package com.emaki.domain.maintenance

import com.emaki.domain.download.DownloadStorageNaming
import com.emaki.domain.settings.DownloadNamingRule

/** Minimal task facts needed to name a migration folder (pure, independent of DB entities). */
data class MigrationFolderTarget(
    val taskId: Long,
    val gid: Long,
    val title: String,
)

/**
 * Pure naming rules for the SAF migration copy. The naming rule template decides the task folder
 * name; segments are sanitized for document providers (reserved characters and control chars
 * become `_`) and capped in length. Fallback names reuse the short-UUID storage folder name.
 */
object DownloadMigrationRules {
    const val SAF_ROOT_FOLDER = "Emaki"
    const val MAX_DIRECTORY_NAME_LENGTH = 80

    private val FORBIDDEN_CHARS = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
    private val SAFE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif")

    fun directoryName(rule: DownloadNamingRule, target: MigrationFolderTarget): String {
        val title = sanitizeSegment(target.title).take(MAX_DIRECTORY_NAME_LENGTH)
        val rendered = rule.template
            .replace("{gid}", target.gid.toString())
            .replace("{title}", title)
        return sanitizeSegment(rendered)
            .take(MAX_DIRECTORY_NAME_LENGTH)
            .trim('.', ' ')
            .ifEmpty { fallbackName(target) }
    }

    /** Assigns unique folder names (case-insensitive, as most SAF providers are) to the tasks. */
    fun assignDirectoryNames(
        rule: DownloadNamingRule,
        targets: List<MigrationFolderTarget>,
    ): Map<Long, String> {
        val used = mutableSetOf<String>()
        val result = LinkedHashMap<Long, String>()
        targets.forEach { target ->
            val base = directoryName(rule, target)
            var candidate = base
            if (!used.add(candidate.lowercase())) {
                val suffix = "_${target.taskId}"
                candidate = base.take(MAX_DIRECTORY_NAME_LENGTH - suffix.length).trimEnd('.', ' ') + suffix
                if (candidate.isBlank() || candidate == suffix) candidate = fallbackName(target)
                used.add(candidate.lowercase())
            }
            result[target.taskId] = candidate
        }
        return result
    }

    fun sanitizeSegment(raw: String): String = buildString(raw.length) {
        raw.forEach { ch ->
            append(if (ch in FORBIDDEN_CHARS || ch.isISOControl()) '_' else ch)
        }
    }.trim()

    fun pageFileName(pageIndex: Int, sourcePath: String): String {
        val extension = sourcePath.substringAfterLast('.', "").lowercase()
            .takeIf { it in SAFE_EXTENSIONS } ?: "jpg"
        return "page_" + (pageIndex + 1).toString().padStart(4, '0') + "." + extension
    }

    fun mimeTypeFor(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        else -> "image/jpeg"
    }

    private fun fallbackName(target: MigrationFolderTarget): String =
        DownloadStorageNaming.folderName(target.taskId)
}
