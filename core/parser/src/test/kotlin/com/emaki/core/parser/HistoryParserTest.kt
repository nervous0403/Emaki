package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryParserTest {
    @Test
    fun parsesHistorySnapshotAndSkipsInvalidEntries() {
        val snapshot = HistoryParser.parse(readFixture("history_snapshot.json")).successValue()

        assertEquals(1, snapshot.version)
        assertEquals(1766480000000L, snapshot.exportedAt)
        assertEquals(2, snapshot.entries.size)

        val first = snapshot.entries[0]
        assertEquals(3101249L, first.gid)
        assertEquals("7fb0ea5a0e", first.token)
        assertEquals("Sample History One", first.title)
        assertEquals("サンプル履歴一", first.titleJpn)
        assertEquals(GalleryCategory.DOUJINSHI, first.category)
        assertEquals("alice", first.uploader)
        assertEquals("2024-01-02 03:04", first.postedAt)
        assertEquals("https://ehgt.org/t/one.jpg", first.thumbUrl)
        assertEquals(4.5, first.rating!!, 0.0001)
        assertEquals("Chinese", first.language)
        assertEquals(12, first.readPage)
        assertEquals(42, first.totalPages)
        assertEquals(1766400000000L, first.lastReadAt)

        val second = snapshot.entries[1]
        assertEquals(4391411L, second.gid)
        assertEquals("Sample History Two", second.title)
        assertEquals(GalleryCategory.MANGA, second.category)
        assertEquals("bob", second.uploader)
        assertEquals("readPage is clamped to totalPages", 20, second.readPage)
        assertEquals(20, second.totalPages)
        assertNull(second.titleJpn)
        assertNull(second.rating)
    }

    @Test
    fun roundTripsThroughSerializeAndParsesBareArray() {
        val snapshot = HistoryParser.parse(readFixture("history_snapshot.json")).successValue()
        val reparsed = HistoryParser.parse(HistoryParser.serialize(snapshot)).successValue()
        assertEquals(snapshot, reparsed)

        val bare = HistoryParser.parse(
            """[{"gid":"7","title":"Bare Entry","readPage":-3,"totalPages":-1}]""",
        ).successValue()
        assertEquals(1, bare.version)
        assertNull(bare.exportedAt)
        val entry = bare.entries.single()
        assertEquals(7L, entry.gid)
        assertEquals("Bare Entry", entry.title)
        assertEquals(GalleryCategory.UNKNOWN, entry.category)
        assertEquals(0, entry.readPage)
        assertEquals(0, entry.totalPages)
        assertEquals(0L, entry.lastReadAt)
    }

    @Test
    fun emptyAndMalformedHistorySnapshots() {
        assertEquals(ParseResult.Empty, HistoryParser.parse("""{"version":1,"entries":[]}"""))
        assertEquals(ParseResult.Empty, HistoryParser.parse("[]"))

        val blank = HistoryParser.parse(" ").failureValue()
        assertEquals("history_snapshot", blank.pageType)
        assertEquals(listOf("json"), blank.missingFields)

        val malformed = HistoryParser.parse("{oops").failureValue()
        assertEquals(listOf("json"), malformed.missingFields)

        val unsupported = HistoryParser.parse("""{"version":2,"entries":[]}""").failureValue()
        assertEquals(listOf("version"), unsupported.missingFields)
        assertEquals("Unsupported history snapshot version: 2", unsupported.detail)

        val badVersion = HistoryParser.parse("""{"version":"one","entries":[]}""").failureValue()
        assertEquals(listOf("version"), badVersion.missingFields)

        val missingEntries = HistoryParser.parse("{}").failureValue()
        assertEquals(listOf("entries"), missingEntries.missingFields)

        val entriesNotArray = HistoryParser.parse("""{"entries":"nope"}""").failureValue()
        assertEquals(listOf("entries"), entriesNotArray.missingFields)

        val invalidEntries = HistoryParser.parse("""{"entries":[{"gid":0},{"title":"no gid"}]}""").failureValue()
        assertEquals(listOf("gid"), invalidEntries.missingFields)
    }
}
