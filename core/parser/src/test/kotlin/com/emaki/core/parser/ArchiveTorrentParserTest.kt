package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveTorrentParserTest {
    @Test
    fun parsesEhArchivePageWithFundsDirectAndHathOptions() {
        val page = ArchiveTorrentParser.parseArchive(readFixture("archive_download_eh.html")).successValue()

        assertEquals("[UnBaLanCE] Satisfied By a Frail Old Geezer 2 [Uncensored]", page.title)
        assertEquals(4373431L, page.gid)
        assertEquals("4b7c0cab85", page.token)
        assertEquals(6982528L, page.gp)
        assertEquals(7902714L, page.credits)

        assertEquals(2, page.directOptions.size)
        val original = page.directOptions[0]
        assertEquals(ArchiveDirectType.ORIGINAL, original.type)
        assertEquals("Download Original Archive", original.label)
        assertEquals("Free!", original.cost)
        assertEquals("145.5 MiB", original.size)
        assertEquals("https://e-hentai.org/archiver.php?gid=4373431&token=4b7c0cab85", original.actionUrl)
        val resample = page.directOptions[1]
        assertEquals(ArchiveDirectType.RESAMPLE, resample.type)
        assertEquals("Download Resample Archive", resample.label)
        assertEquals("28.49 MiB", resample.size)

        assertEquals("https://e-hentai.org/archiver.php?gid=4373431&token=4b7c0cab85", page.hathFormAction)
        assertEquals(5, page.hathOptions.size)
        assertEquals(
            ArchiveHathOption(
                resolutionKey = "org",
                label = "Original",
                size = "145.5 MiB",
                cost = "Free",
                enabled = true,
            ),
            page.hathOptions.first(),
        )
        assertEquals("800", page.hathOptions[1].resolutionKey)
        assertEquals("7.14 MiB", page.hathOptions[1].size)
        assertEquals("2560", page.hathOptions.last().resolutionKey)
        assertEquals("123.3 MiB", page.hathOptions.last().size)
        assertTrue(page.hathOptions.all { it.enabled })
    }

    @Test
    fun parsesExArchivePageWithMissingFundsAndDisabledHathOptions() {
        val page = ArchiveTorrentParser.parseArchive(readFixture("archive_download_ex.html")).successValue()

        assertTrue(page.title!!.startsWith("[Super Melons] My buddy Krilin"))
        assertEquals(4373279L, page.gid)
        assertEquals("c558524c89", page.token)
        assertNull(page.gp)
        assertNull(page.credits)
        assertEquals("23.94 MiB", page.directOptions.first { it.type == ArchiveDirectType.ORIGINAL }.size)
        assertEquals("14.37 MiB", page.directOptions.first { it.type == ArchiveDirectType.RESAMPLE }.size)

        assertEquals(5, page.hathOptions.size)
        val enabled = page.hathOptions.filter { it.enabled }
        assertEquals(listOf("org", "800", "1280"), enabled.map { it.resolutionKey })
        val disabled = page.hathOptions.filterNot { it.enabled }
        assertEquals(listOf("1920x", "2560x"), disabled.map { it.label })
        assertTrue(disabled.all { it.resolutionKey == null && it.size == "N/A" && it.cost == "N/A" })
    }

    @Test
    fun parsesArchiveDownloadReadyLinkAndHandlesBoundaries() {
        val url = ArchiveTorrentParser.parseArchiveDownloadUrl(readFixture("archive_ready.html")).successValue()
        assertEquals(
            "https://e-hentai.org/archiver.php?gid=4373431&token=4b7c0cab85&act=download&key=abc123",
            url,
        )

        assertEquals(
            "archive_download",
            ArchiveTorrentParser.parseArchiveDownloadUrl("<div id=\"db\"><p>No link</p></div>").failureValue().pageType,
        )
        assertEquals(
            ParseResult.Restricted(RestrictionReason.LOGIN_REQUIRED),
            ArchiveTorrentParser.parseArchiveDownloadUrl(readFixture("restricted_login.html")),
        )

        val blank = ArchiveTorrentParser.parseArchive(" ").failureValue()
        assertEquals("archive", blank.pageType)
        assertEquals(listOf("html"), blank.missingFields)
        val noDb = ArchiveTorrentParser.parseArchive("<html><body>nothing</body></html>").failureValue()
        assertEquals(listOf("db"), noDb.missingFields)
        val noOptions = ArchiveTorrentParser.parseArchive("<div id=\"db\"><h1>Only Title</h1></div>").failureValue()
        assertEquals("archive", noOptions.pageType)
        assertEquals(listOf("options"), noOptions.missingFields)
    }

    @Test
    fun parsesArchiveRequestStatesForReadyQueuedFundsExpiredAndUnknown() {
        assertEquals(
            ArchiveRequestState.Ready("https://e-hentai.org/archiver.php?gid=4373431&token=4b7c0cab85&act=download&key=abc123"),
            ArchiveTorrentParser.parseArchiveRequestState(readFixture("archive_ready.html")).successValue(),
        )
        assertEquals(
            ArchiveRequestState.Queued,
            ArchiveTorrentParser.parseArchiveRequestState(readFixture("archive_request_queued.html")).successValue(),
        )
        assertEquals(
            ArchiveRequestState.InsufficientFunds,
            ArchiveTorrentParser.parseArchiveRequestState(readFixture("archive_request_insufficient_gp.html")).successValue(),
        )
        assertEquals(
            ArchiveRequestState.LinkExpired,
            ArchiveTorrentParser.parseArchiveRequestState(readFixture("archive_request_link_expired.html")).successValue(),
        )
        assertEquals(
            ArchiveRequestState.Preparing(
                "https://archive.example.test/archive/4373431/0123456789abcdef/abc123/1",
            ),
            ArchiveTorrentParser.parseArchiveRequestState(readFixture("archive_request_preparing.html")).successValue(),
        )
        assertEquals(
            ArchiveRequestState.HathUnavailable,
            ArchiveTorrentParser.parseArchiveRequestState(readFixture("archive_request_hath_unavailable.html"))
                .successValue(),
        )
        assertEquals(
            ArchiveRequestState.Ready("/archive/4373431/0123456789abcdef/abc123/1?start=1"),
            ArchiveTorrentParser.parseArchiveRequestState(readFixture("archive_ready_relative.html")).successValue(),
        )
        assertEquals(
            ParseResult.Restricted(RestrictionReason.LOGIN_REQUIRED),
            ArchiveTorrentParser.parseArchiveRequestState(readFixture("restricted_login.html")),
        )

        val funds = ArchiveTorrentParser.parseArchiveRequestState(
            "<div id=\"db\"><p>You don't have enough Credits for this archive.</p></div>",
        ).successValue()
        assertEquals(ArchiveRequestState.InsufficientFunds, funds)
        val queued = ArchiveTorrentParser.parseArchiveRequestState(
            "<div id=\"db\"><p>Your archive has been added to the queue.</p></div>",
        ).successValue()
        assertEquals(ArchiveRequestState.Queued, queued)
        val locatingWithoutUrl = ArchiveTorrentParser.parseArchiveRequestState(
            "<div id=\"db\"><p>Locating archive server and preparing file for download...</p></div>",
        ).successValue()
        assertEquals(ArchiveRequestState.Queued, locatingWithoutUrl)
        val hath = ArchiveTorrentParser.parseArchiveRequestState(
            "<div id=\"db\"><p>You must have a H@H client assigned to your account to use this feature.</p></div>",
        ).successValue()
        assertEquals(ArchiveRequestState.HathUnavailable, hath)

        val blank = ArchiveTorrentParser.parseArchiveRequestState(" ").failureValue()
        assertEquals("archive_request", blank.pageType)
        assertEquals(listOf("html"), blank.missingFields)
        val unknown = ArchiveTorrentParser.parseArchiveRequestState(
            "<div id=\"db\"><p>Something unexpected happened.</p></div>",
        ).failureValue()
        assertEquals("archive_request", unknown.pageType)
        assertEquals(listOf("outcome"), unknown.missingFields)
    }

    @Test
    fun parsesMultiTorrentFixture() {
        val page = ArchiveTorrentParser.parseTorrents(readFixture("torrent_list_multi.html")).successValue()

        assertTrue(page.title!!.startsWith("[Uniyaa (Ikinari Mojio)]"))
        assertEquals(2, page.torrents.size)
        val first = page.torrents[0]
        assertEquals(2052868L, first.gtid)
        assertEquals("2026-04-26 05:14", first.postedAt)
        assertEquals("252.0 MiB", first.size)
        assertEquals(13, first.seeds)
        assertEquals(4, first.peers)
        assertEquals(50, first.downloads)
        assertEquals("Konazumi", first.uploader)
        assertEquals(
            "https://ehtracker.org/get/3905209/96d5199ddac01181000340a59bb84c218faf0b16.torrent",
            first.torrentUrl,
        )
        assertEquals("magnet:?xt=urn:btih:96d5199ddac01181000340a59bb84c218faf0b16", first.magnetUrl)
        assertTrue(first.title.startsWith("[Uniyaa"))
        assertTrue(first.title.endsWith(".zip"))
        assertFalse(first.isOutdated)

        val second = page.torrents[1]
        assertEquals(2052869L, second.gtid)
        assertEquals("14.21 MiB", second.size)
        assertEquals(11, second.seeds)
        assertEquals(2, second.peers)
        assertEquals(33, second.downloads)
        assertEquals("magnet:?xt=urn:btih:713846c3ddf05826d4443790a5b6619eae734d71", second.magnetUrl)
    }

    @Test
    fun parsesSingleTorrentAndEmptyOrMalformedPages() {
        val page = ArchiveTorrentParser.parseTorrents(readFixture("torrent_list_single.html")).successValue()

        assertTrue(page.title!!.contains("Servant of the Serpent"))
        assertEquals(1, page.torrents.size)
        val torrent = page.torrents.single()
        assertEquals(2314311L, torrent.gtid)
        assertEquals("2026-11-06 12:05", torrent.postedAt)
        assertEquals("6.79 GiB", torrent.size)
        assertEquals(10, torrent.seeds)
        assertEquals(3, torrent.peers)
        assertEquals(119, torrent.downloads)
        assertEquals("ginfizz1014", torrent.uploader)
        assertEquals(
            "https://ehtracker.org/get/4307852/olx4xjefmwq52sfd5z/bb3837ff9d57f15caa3cb35a226ac2c8dca2b01a.torrent",
            torrent.torrentUrl,
        )
        assertEquals("magnet:?xt=urn:btih:bb3837ff9d57f15caa3cb35a226ac2c8dca2b01a", torrent.magnetUrl)

        val queryStripped = ArchiveTorrentParser.parseTorrents(
            """
            <div id="torrentinfo">
                <form method="post" action="/gallerytorrents.php">
                    <input type="hidden" name="gtid" value="7"/>
                    <table><tr>
                        <td><span>Posted:</span> <span style="color:red">2020-01-01 00:00</span></td>
                        <td><span>Size:</span> 1.0 MiB</td>
                    </tr></table>
                    <a href="https://ehtracker.org/get/1/0123456789abcdef0123456789abcdef01234567.torrent?p=secret">archive.zip</a>
                </form>
            </div>
            """.trimIndent(),
        ).successValue()
        val stripped = queryStripped.torrents.single()
        assertEquals(
            "https://ehtracker.org/get/1/0123456789abcdef0123456789abcdef01234567.torrent",
            stripped.torrentUrl,
        )
        assertEquals("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567", stripped.magnetUrl)
        assertTrue(stripped.isOutdated)

        val empty = ArchiveTorrentParser.parseTorrents("<div id=\"torrentinfo\"><h1>No Torrents</h1></div>")
        assertEquals(ParseResult.Empty, empty)
        val malformed = ArchiveTorrentParser.parseTorrents("<html><body>nothing</body></html>").failureValue()
        assertEquals("gallery_torrents", malformed.pageType)
        assertEquals(listOf("torrentinfo"), malformed.missingFields)
        assertEquals(
            ParseResult.Restricted(RestrictionReason.LOGIN_REQUIRED),
            ArchiveTorrentParser.parseTorrents(readFixture("restricted_login.html")),
        )
    }
}
