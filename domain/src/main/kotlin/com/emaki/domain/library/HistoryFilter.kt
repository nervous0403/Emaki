package com.emaki.domain.library

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * Local history filters: keyword search over entry metadata and the site-compatible date jump
 * grammar (`jump=<1..9><y|m|w|d>` / `seek=YYYY-MM-DD`) resolved into an inclusive local-day cutoff.
 */
object HistoryFilter {
    private val JUMP = Regex("^jump=([1-9])([ymwd])$")
    private val SEEK = Regex("^seek=(\\d{4}-\\d{2}-\\d{2})$")

    fun parseDateJump(
        param: String,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): LocalDate? {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        JUMP.matchEntire(param)?.let { match ->
            val count = match.groupValues[1].toLong()
            return when (match.groupValues[2]) {
                "d" -> today.minusDays(count)
                "w" -> today.minusWeeks(count)
                "m" -> today.minusMonths(count)
                "y" -> today.minusYears(count)
                else -> null
            }
        }
        SEEK.matchEntire(param)?.let { match ->
            return runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull()
        }
        return null
    }

    fun filter(
        entries: List<HistoryEntry>,
        keyword: String,
        fromDate: LocalDate?,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<HistoryEntry> {
        val query = keyword.trim().lowercase(Locale.ROOT)
        if (query.isEmpty() && fromDate == null) return entries
        return entries.filter { entry ->
            val matchesKeyword = query.isEmpty() || matchesKeyword(entry, query)
            val matchesDate = fromDate == null ||
                !Instant.ofEpochMilli(entry.lastReadAt).atZone(zone).toLocalDate().isBefore(fromDate)
            matchesKeyword && matchesDate
        }
    }

    fun matchesKeyword(entry: HistoryEntry, query: String): Boolean {
        if (query.isEmpty()) return true
        return entry.gid.toString().contains(query) ||
            listOfNotNull(entry.title, entry.titleJpn, entry.uploader, entry.language, entry.category.name)
                .any { it.lowercase(Locale.ROOT).contains(query) }
    }
}
