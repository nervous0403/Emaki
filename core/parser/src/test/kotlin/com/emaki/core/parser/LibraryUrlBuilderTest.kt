package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LibraryUrlBuilderTest {
    private val e = GalleryUrlBuilder()
    private val ex = GalleryUrlBuilder("https://exhentai.org")

    @Test
    fun favoritesUrlsCoverFolderFiltersOrderAndCursorPagination() {
        assertEquals("https://e-hentai.org/favorites.php", e.favorites())
        assertEquals(
            "https://e-hentai.org/favorites.php?favcat=0",
            e.favorites(FavoritesQuery(folder = 0)),
        )
        assertEquals(
            "https://e-hentai.org/favorites.php?favcat=0&next=2301191-1622386290",
            e.favorites(FavoritesQuery(folder = 0, next = "2301191-1622386290")),
        )
        assertEquals(
            "https://e-hentai.org/favorites.php?favcat=0&prev=1-0",
            e.favorites(FavoritesQuery(folder = 0, prev = "1-0")),
        )
        assertEquals(
            "https://e-hentai.org/favorites.php?favcat=3&f_search=female%3Ahalo&inline_set=fs_f&next=10-20",
            e.favorites(
                FavoritesQuery(
                    folder = 3,
                    keyword = "female:halo",
                    order = FavoriteOrder.FAVORITED,
                    next = "10-20",
                ),
            ),
        )
        assertEquals(
            "https://exhentai.org/favorites.php?inline_set=fs_p",
            ex.favorites(FavoritesQuery(order = FavoriteOrder.PUBLISHED)),
        )
        assertEquals(
            "https://e-hentai.org/favorites.php",
            e.favorites(FavoritesQuery(keyword = "   ")),
        )
        assertEquals(
            "https://e-hentai.org/favorites.php?favcat=0&jump=1d",
            e.favorites(FavoritesQuery(folder = 0, dateJump = "jump=1d")),
        )
        assertEquals(
            "https://e-hentai.org/favorites.php?favcat=2&f_search=x&inline_set=fs_p&seek=2024-01-02",
            e.favorites(
                FavoritesQuery(
                    folder = 2,
                    keyword = "x",
                    order = FavoriteOrder.PUBLISHED,
                    dateJump = "seek=2024-01-02",
                ),
            ),
        )

        val fixture = FavoritesParser.parse(readFixture("favorites_list.html")).successValue()
        assertEquals(
            fixture.pagination.nextUrl,
            e.favorites(FavoritesQuery(folder = fixture.selectedFolder, next = "2301191-1622386290")),
        )
        assertEquals(
            fixture.pagination.lastUrl,
            e.favorites(FavoritesQuery(folder = fixture.selectedFolder, prev = "1-0")),
        )
        assertEquals(FavoriteOrder.FAVORITED, fixture.order)
    }

    @Test
    fun favoritesQueryValidation() {
        assertThrows(IllegalArgumentException::class.java) { FavoritesQuery(folder = -1) }
        assertThrows(IllegalArgumentException::class.java) { FavoritesQuery(folder = 10) }
        assertThrows(IllegalArgumentException::class.java) {
            FavoritesQuery(next = "1-2", prev = "3-4")
        }
        assertThrows(IllegalArgumentException::class.java) { FavoritesQuery(next = "abc") }
        assertThrows(IllegalArgumentException::class.java) { FavoritesQuery(prev = "1-abc") }
        assertThrows(IllegalArgumentException::class.java) { FavoritesQuery(dateJump = "jump=0d") }
        assertThrows(IllegalArgumentException::class.java) { FavoritesQuery(dateJump = "seek=2024-1-2") }
        assertThrows(IllegalArgumentException::class.java) { FavoritesQuery(dateJump = "page=2") }
    }

    @Test
    fun watchedAndPopularUrls() {
        assertEquals("https://e-hentai.org/watched", e.watched())
        assertEquals(
            "https://e-hentai.org/watched?f_cats=128&f_search=female%3Ahalo&page=1",
            e.watched(
                GallerySearchQuery(
                    keyword = "female:halo",
                    hiddenCategories = setOf(GalleryCategory.ASIAN_PORN),
                    page = 1,
                ),
            ),
        )
        assertEquals(
            "https://exhentai.org/watched?advsearch=1&f_sname=on&f_sr=on&f_srdd=4",
            ex.watched(GallerySearchQuery(advanceFlags = setOf(AdvanceSearchFlag.SNAME), minRating = 4)),
        )
        assertEquals("https://e-hentai.org/popular", e.popular())
        assertEquals("https://e-hentai.org/popular?page=2", e.popular(page = 2))
        assertEquals("https://exhentai.org/popular", ex.popular())
        assertThrows(IllegalArgumentException::class.java) { e.popular(page = -1) }
    }

    @Test
    fun topListUrlsAgreeWithFixtures() {
        assertEquals("https://e-hentai.org/toplist.php", e.topLists())
        assertEquals("https://e-hentai.org/toplist.php?tl=15", e.topList(15))
        assertEquals("https://e-hentai.org/toplist.php?tl=15&p=1", e.topList(15, page = 1))
        assertEquals("https://e-hentai.org/toplist.php?tl=11&p=199", e.topList(11, page = 199))
        assertThrows(IllegalArgumentException::class.java) { e.topList(0) }
        assertThrows(IllegalArgumentException::class.java) { e.topList(15, page = -1) }
        assertThrows(IllegalArgumentException::class.java) { e.topList(15, page = 200) }

        val ranked = TopListParser.parseRankedGalleries(readFixture("toplist_galleries.html")).successValue()
        assertEquals(ranked.pagination.nextUrl, e.topList(15, page = 1))

        val overview = TopListParser.parse(readFixture("toplist_overview.html")).successValue()
        assertEquals(11, overview.boards.first().topListId)
        assertEquals(
            "https://e-hentai.org/toplist.php?tl=${overview.boards.first().topListId}",
            e.topList(overview.boards.first().topListId),
        )
        for (board in overview.boards) {
            assertEquals(
                "https://e-hentai.org/toplist.php?tl=${board.topListId}",
                e.topList(board.topListId),
            )
        }
    }

    @Test
    fun archiveTorrentAndSiteConfigUrlsAgreeWithFixtures() {
        assertEquals(
            "https://e-hentai.org/archiver.php?gid=4373431&token=4b7c0cab85",
            e.archive(4373431, "4b7c0cab85"),
        )
        assertEquals(
            "https://e-hentai.org/archiver.php?gid=4373431&token=4b7c0cab85&or=org",
            e.archive(4373431, "4b7c0cab85", resolution = "org"),
        )
        assertEquals(
            "https://e-hentai.org/archiver.php?gid=1&token=tok&or=1280",
            e.archive(1, "tok", resolution = "1280"),
        )
        assertThrows(IllegalArgumentException::class.java) { e.archive(0, "tok") }
        assertThrows(IllegalArgumentException::class.java) { e.archive(1, " ") }
        assertThrows(IllegalArgumentException::class.java) { e.archive(1, "bad/token") }
        assertThrows(IllegalArgumentException::class.java) { e.archive(1, "tok", resolution = "abc") }
        assertThrows(IllegalArgumentException::class.java) { e.archive(1, "tok", resolution = "12345") }

        val ehArchive = ArchiveTorrentParser.parseArchive(readFixture("archive_download_eh.html")).successValue()
        assertEquals(
            ehArchive.directOptions.first().actionUrl,
            e.archive(ehArchive.gid!!, ehArchive.token!!),
        )
        assertEquals(ehArchive.hathFormAction, e.archive(ehArchive.gid!!, ehArchive.token!!))
        val exArchive = ArchiveTorrentParser.parseArchive(readFixture("archive_download_ex.html")).successValue()
        assertEquals(
            exArchive.directOptions.first().actionUrl,
            ex.archive(exArchive.gid!!, exArchive.token!!),
        )

        assertEquals(
            "https://e-hentai.org/gallerytorrents.php?gid=3906770&t=4d49b5c7bf",
            e.torrents(3906770, "4d49b5c7bf"),
        )
        assertEquals(
            "https://exhentai.org/gallerytorrents.php?gid=1&t=tok",
            ex.torrents(1, "tok"),
        )
        assertThrows(IllegalArgumentException::class.java) { e.torrents(0, "tok") }
        assertThrows(IllegalArgumentException::class.java) { e.torrents(1, "bad/token") }

        assertEquals("https://e-hentai.org/uconfig.php", e.uconfig())
        assertEquals("https://exhentai.org/uconfig.php", ex.uconfig())
        assertEquals("https://e-hentai.org/mytags", e.myTags())
        assertEquals("https://exhentai.org/mytags", ex.myTags())
    }

    @Test
    fun suggestionFormAndApiEndpoint() {
        assertEquals("https://api.e-hentai.org/api.php", e.apiUrl())
        assertEquals("https://api.e-hentai.org/api.php", ex.apiUrl())

        val form = e.tagSuggestForm("  female:gl ")
        assertEquals(linkedMapOf("method" to "tagsuggest", "text" to "female:gl"), form)
        assertEquals(listOf("method", "text"), form.keys.toList())
        assertThrows(IllegalArgumentException::class.java) { e.tagSuggestForm("   ") }
    }
}
