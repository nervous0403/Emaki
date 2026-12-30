package com.emaki.core.network

/** Metadata of one request attempt. Never contains URLs, headers or bodies. */
data class RequestDiagnostic(
    val timestampMillis: Long,
    val client: String,
    val method: String,
    val host: String,
    val statusCode: Int?,
    val errorType: String?,
    val durationMillis: Long,
    val attempt: Int,
    val maxAttempts: Int,
)

class RequestDiagnostics(capacity: Int = 50) {
    private val capacity = capacity.coerceAtLeast(1)
    private val entries = ArrayDeque<RequestDiagnostic>(this.capacity)
    private val lock = Any()

    fun record(entry: RequestDiagnostic) {
        synchronized(lock) {
            if (entries.size == this.capacity) entries.removeFirst()
            entries.addLast(entry)
        }
    }

    /** Newest first. */
    fun recent(limit: Int = capacity): List<RequestDiagnostic> = synchronized(lock) {
        val count = limit.coerceAtLeast(0).coerceAtMost(entries.size)
        entries.takeLast(count).reversed()
    }

    /** Newest first, only failed attempts. */
    fun failures(limit: Int = 10): List<RequestDiagnostic> = synchronized(lock) {
        if (limit <= 0) {
            emptyList()
        } else {
            entries.asSequence().filter { it.errorType != null }.toList().takeLast(limit).reversed()
        }
    }

    fun clear() {
        synchronized(lock) { entries.clear() }
    }
}
