package com.emaki.domain.library

import com.emaki.domain.gallery.GalleryCategory
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryFilterTest {
    private val shanghai = ZoneId.of("Asia/Shanghai")
    private val now = Instant.parse("2026-12-24T04:00:00Z").toEpochMilli() // 2026-12-24 12:00 in Shanghai

    private fun localMillis(text: String): Long =
        java.time.LocalDateTime.parse(text).atZone(shanghai).toInstant().toEpochMilli()

    private fun entry(
        gid: Long,
        lastReadAt: Long,
        title: String? = "Gallery $gid",
        uploader: String? = null,
        category: GalleryCategory = GalleryCategory.UNKNOWN,
    ) = HistoryEntry(
        gid = gid,
        title = title,
        uploader = uploader,
        category = category,
        lastReadAt = lastReadAt,
    )

    @Test
    fun relativeDateJumpResolvesToLocalCutoffFromInjectedClock() {
        assertEquals(LocalDate.of(2026, 12, 23), HistoryFilter.parseDateJump("jump=1d", now, shanghai))
        assertEquals(LocalDate.of(2026, 12, 21), HistoryFilter.parseDateJump("jump=3d", now, shanghai))
        assertEquals(LocalDate.of(2026, 12, 17), HistoryFilter.parseDateJump("jump=1w", now, shanghai))
        assertEquals(LocalDate.of(2026, 12, 10), HistoryFilter.parseDateJump("jump=2w", now, shanghai))
        assertEquals(LocalDate.of(2026, 11, 24), HistoryFilter.parseDateJump("jump=1m", now, shanghai))
        assertEquals(LocalDate.of(2026, 6, 24), HistoryFilter.parseDateJump("jump=6m", now, shanghai))
        assertEquals(LocalDate.of(2025, 12, 24), HistoryFilter.parseDateJump("jump=1y", now, shanghai))
        assertEquals(LocalDate.of(2024, 12, 24), HistoryFilter.parseDateJump("jump=2y", now, shanghai))
    }

    @Test
    fun dateJumpUsesInjectedZoneAtLocalMidnight() {
        // 2026-12-23T16:30Z is already 2026-12-24 00:30 in Shanghai while still 12-23 in UTC.
        val justAfterLocalMidnight = Instant.parse("2026-12-23T16:30:00Z").toEpochMilli()
        assertEquals(
            LocalDate.of(2026, 12, 23),
            HistoryFilter.parseDateJump("jump=1d", justAfterLocalMidnight, shanghai),
        )
        assertEquals(
            LocalDate.of(2026, 12, 22),
            HistoryFilter.parseDateJump("jump=1d", justAfterLocalMidnight, ZoneId.of("UTC")),
        )
    }

    @Test
    fun seekDateParsesIsoDateAndRejectsMalformedParams() {
        assertEquals(LocalDate.of(2026, 12, 20), HistoryFilter.parseDateJump("seek=2026-12-20", now, shanghai))
        assertNull(HistoryFilter.parseDateJump("seek=2026-02-30", now, shanghai))
        assertNull(HistoryFilter.parseDateJump("seek=2026-2-1", now, shanghai))
        assertNull(HistoryFilter.parseDateJump("jump=0d", now, shanghai))
        assertNull(HistoryFilter.parseDateJump("jump=10d", now, shanghai))
        assertNull(HistoryFilter.parseDateJump("jump=1h", now, shanghai))
        assertNull(HistoryFilter.parseDateJump("page=2", now, shanghai))
    }

    @Test
    fun keywordFilterMatchesMetadataCaseInsensitivelyAndTrimsInput() {
        val entries = listOf(
            entry(1L, 1_000L, title = "Moon Library", uploader = "AOI"),
            entry(2L, 2_000L, title = "雨夜列车", uploader = "kaze", category = GalleryCategory.DOUJINSHI),
            entry(3L, 3_000L, title = "夏日的信", uploader = "momo", category = GalleryCategory.MANGA),
        )

        assertEquals(listOf(1L), HistoryFilter.filter(entries, "  moon ", null, shanghai).map { it.gid })
        assertEquals(listOf(1L), HistoryFilter.filter(entries, "aoi", null, shanghai).map { it.gid })
        assertEquals(listOf(2L), HistoryFilter.filter(entries, "doujinshi", null, shanghai).map { it.gid })
        assertEquals(listOf(2L), HistoryFilter.filter(entries, "列车", null, shanghai).map { it.gid })
        assertEquals(listOf(3L), HistoryFilter.filter(entries, "3", null, shanghai).map { it.gid })
        assertTrue(HistoryFilter.filter(entries, "missing", null, shanghai).isEmpty())
        assertEquals(entries, HistoryFilter.filter(entries, "   ", null, shanghai))
    }

    @Test
    fun dateCutoffIsInclusiveOfLocalMidnightAndRespectsZone() {
        val entries = listOf(
            entry(1L, localMillis("2026-12-20T00:00:00")),
            entry(2L, localMillis("2026-12-19T23:59:59")),
            entry(3L, localMillis("2026-12-22T12:00:00")),
        )
        val filtered = HistoryFilter.filter(entries, "", LocalDate.of(2026, 12, 20), shanghai)
        assertEquals(listOf(1L, 3L), filtered.map { it.gid })

        // Same instants under UTC: 2026-12-20 00:00 Shanghai is 2026-12-19 16:00 UTC.
        val utc = HistoryFilter.filter(entries, "", LocalDate.of(2026, 12, 20), ZoneId.of("UTC"))
        assertEquals(listOf(3L), utc.map { it.gid })
    }

    @Test
    fun keywordAndDateFiltersCombine() {
        val entries = listOf(
            entry(1L, localMillis("2026-12-24T09:00:00"), title = "Moon Library"),
            entry(2L, localMillis("2026-12-22T09:00:00"), title = "Moon Again"),
            entry(3L, localMillis("2026-12-24T10:00:00"), title = "Rain"),
        )
        val filtered = HistoryFilter.filter(entries, "moon", LocalDate.of(2026, 12, 23), shanghai)
        assertEquals(listOf(1L), filtered.map { it.gid })
    }
}
