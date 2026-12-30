package com.emaki.domain.library

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryGroupingTest {
    private val shanghai = ZoneId.of("Asia/Shanghai")

    private fun localMillis(zone: ZoneId, text: String): Long =
        LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun entry(gid: Long, lastReadAt: Long) =
        HistoryEntry(gid = gid, title = "Gallery $gid", lastReadAt = lastReadAt)

    @Test
    fun groupsByLocalDateIntoTodayYesterdayAndEarlierNewestFirst() {
        val now = localMillis(shanghai, "2026-12-23T15:00:00")
        val entries = listOf(
            entry(1L, localMillis(shanghai, "2026-12-23T00:05:00")),
            entry(2L, localMillis(shanghai, "2026-12-23T14:30:00")),
            entry(3L, localMillis(shanghai, "2026-12-22T23:59:59")),
            entry(4L, localMillis(shanghai, "2026-12-22T00:00:00")),
            entry(5L, localMillis(shanghai, "2026-12-20T12:00:00")),
            entry(6L, localMillis(shanghai, "2026-12-21T08:00:00")),
        )

        val groups = HistoryGrouping.group(entries, now, shanghai)

        assertEquals(
            listOf(
                HistoryGroupKind.TODAY,
                HistoryGroupKind.YESTERDAY,
                HistoryGroupKind.EARLIER,
                HistoryGroupKind.EARLIER,
            ),
            groups.map { it.kind },
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 23),
                LocalDate.of(2026, 12, 22),
                LocalDate.of(2026, 12, 21),
                LocalDate.of(2026, 12, 20),
            ),
            groups.map { it.date },
        )
        assertEquals(listOf(2L, 1L), groups[0].entries.map { it.gid })
        assertEquals(listOf(3L, 4L), groups[1].entries.map { it.gid })
        assertEquals(listOf(6L), groups[2].entries.map { it.gid })
        assertEquals(listOf(5L), groups[3].entries.map { it.gid })
    }

    @Test
    fun midnightBoundaryUsesLocalCalendarDayNotUtcDate() {
        val now = Instant.parse("2026-12-22T16:10:00Z").toEpochMilli()
        // 16:30Z is already 2026-12-23 00:30 in Shanghai; 15:59Z is 2026-12-22 23:59.
        val afterLocalMidnight = Instant.parse("2026-12-22T16:30:00Z").toEpochMilli()
        val beforeLocalMidnight = Instant.parse("2026-12-22T15:59:00Z").toEpochMilli()

        val groups = HistoryGrouping.group(
            listOf(entry(1L, afterLocalMidnight), entry(2L, beforeLocalMidnight)),
            now,
            shanghai,
        )

        assertEquals(2, groups.size)
        assertEquals(HistoryGroupKind.TODAY, groups[0].kind)
        assertEquals(LocalDate.of(2026, 12, 23), groups[0].date)
        assertEquals(listOf(1L), groups[0].entries.map { it.gid })
        assertEquals(HistoryGroupKind.YESTERDAY, groups[1].kind)
        assertEquals(LocalDate.of(2026, 12, 22), groups[1].date)
        assertEquals(listOf(2L), groups[1].entries.map { it.gid })
    }

    @Test
    fun dstTransitionsKeepEntriesOnTheirLocalCalendarDay() {
        val newYork = ZoneId.of("America/New_York")

        // Spring forward: 2026-03-08 is a 23-hour day.
        val springDayLength =
            localMillis(newYork, "2026-03-08T12:00:00") - localMillis(newYork, "2026-03-07T12:00:00")
        assertEquals(23L * 60 * 60 * 1000, springDayLength)
        val spring = HistoryGrouping.group(
            listOf(
                entry(1L, localMillis(newYork, "2026-03-08T00:30:00")),
                entry(2L, localMillis(newYork, "2026-03-07T23:30:00")),
            ),
            localMillis(newYork, "2026-03-08T12:00:00"),
            newYork,
        )
        assertEquals(listOf(LocalDate.of(2026, 3, 8), LocalDate.of(2026, 3, 7)), spring.map { it.date })
        assertEquals(listOf(HistoryGroupKind.TODAY, HistoryGroupKind.YESTERDAY), spring.map { it.kind })

        // Fall back: 2026-11-01 is a 25-hour day.
        val fallDayLength =
            localMillis(newYork, "2026-11-01T23:30:00") - localMillis(newYork, "2026-10-31T23:30:00")
        assertEquals(25L * 60 * 60 * 1000, fallDayLength)
        val fall = HistoryGrouping.group(
            listOf(
                entry(3L, localMillis(newYork, "2026-11-01T01:30:00")),
                entry(4L, localMillis(newYork, "2026-11-01T23:00:00")),
                entry(5L, localMillis(newYork, "2026-10-31T23:30:00")),
            ),
            localMillis(newYork, "2026-11-01T23:30:00"),
            newYork,
        )
        assertEquals(listOf(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 10, 31)), fall.map { it.date })
        assertEquals(listOf(HistoryGroupKind.TODAY, HistoryGroupKind.YESTERDAY), fall.map { it.kind })
        assertEquals(listOf(4L, 3L), fall[0].entries.map { it.gid })
        assertEquals(listOf(5L), fall[1].entries.map { it.gid })
    }

    @Test
    fun returnsEmptyForNoEntriesAndBreaksTimestampTiesByGidDescending() {
        assertTrue(HistoryGrouping.group(emptyList(), nowMillis = 0L, zone = shanghai).isEmpty())

        val now = localMillis(shanghai, "2026-12-23T10:00:00")
        val sameMoment = localMillis(shanghai, "2026-12-23T09:00:00")
        val groups = HistoryGrouping.group(
            listOf(entry(7L, sameMoment), entry(9L, sameMoment), entry(8L, sameMoment)),
            now,
            shanghai,
        )

        assertEquals(1, groups.size)
        assertEquals(listOf(9L, 8L, 7L), groups.single().entries.map { it.gid })
    }
}
