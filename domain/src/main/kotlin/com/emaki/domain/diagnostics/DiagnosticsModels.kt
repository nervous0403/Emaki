package com.emaki.domain.diagnostics

import com.emaki.core.common.result.AppResult

/** Sanitized parser failure metadata (never contains page HTML, URLs, headers or cookies). */
data class ParseFailureSummary(
    val timestampMillis: Long,
    val pageType: String,
    val missingFields: List<String>,
)

/**
 * Bounded, process-wide ring buffer of parser failure metadata rendered into the local
 * diagnostics package. Only page type and missing field names are kept.
 */
object ParseFailureRecorder {
    const val MAX_ENTRIES: Int = 20
    private const val MAX_FIELD_LENGTH = 64
    private const val MAX_FIELDS = 8
    private val lock = Any()
    private val entries = ArrayDeque<ParseFailureSummary>()

    fun record(
        pageType: String,
        missingFields: List<String>,
        timestampMillis: Long = System.currentTimeMillis(),
    ) {
        val sanitizedType = pageType.trim().take(MAX_FIELD_LENGTH).ifEmpty { "unknown" }
        val sanitizedFields = missingFields
            .map { it.trim().take(MAX_FIELD_LENGTH) }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_FIELDS)
        synchronized(lock) {
            entries.addLast(ParseFailureSummary(timestampMillis, sanitizedType, sanitizedFields))
            while (entries.size > MAX_ENTRIES) entries.removeFirst()
        }
    }

    fun snapshot(): List<ParseFailureSummary> = synchronized(lock) { entries.toList() }

    fun clear() {
        synchronized(lock) { entries.clear() }
    }
}

/** Read-only export boundary for the local diagnostics package (redacted, no secrets). */
interface DiagnosticsPackageRepository {
    suspend fun export(): AppResult<String>
}
