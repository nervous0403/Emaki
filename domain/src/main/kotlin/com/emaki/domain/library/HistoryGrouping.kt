package com.emaki.domain.library

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class HistoryGroupKind {
    TODAY,
    YESTERDAY,
    EARLIER,
}

/**
 * History rows for one local calendar day. The prototype renders monotone date tickers:
 * today/yesterday carry the localized day word plus `yyyy-MM-dd`, earlier days use the date;
 * the UI owns the wording, domain only classifies the day.
 */
data class HistoryDateGroup(
    val kind: HistoryGroupKind,
    val date: LocalDate,
    val entries: List<HistoryEntry>,
)

object HistoryGrouping {
    /**
     * Groups history entries by local calendar date in [zone] (not fixed 24h buckets, so DST
     * boundaries stay correct) and orders groups newest-day-first, entries by last read desc.
     */
    fun group(
        entries: List<HistoryEntry>,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<HistoryDateGroup> {
        if (entries.isEmpty()) return emptyList()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val yesterday = today.minusDays(1)
        return entries
            .groupBy { Instant.ofEpochMilli(it.lastReadAt).atZone(zone).toLocalDate() }
            .map { (date, dayEntries) ->
                val kind = when (date) {
                    today -> HistoryGroupKind.TODAY
                    yesterday -> HistoryGroupKind.YESTERDAY
                    else -> HistoryGroupKind.EARLIER
                }
                HistoryDateGroup(
                    kind = kind,
                    date = date,
                    entries = dayEntries.sortedWith(
                        compareByDescending<HistoryEntry> { it.lastReadAt }
                            .thenByDescending { it.gid },
                    ),
                )
            }
            .sortedByDescending { it.date }
    }
}
