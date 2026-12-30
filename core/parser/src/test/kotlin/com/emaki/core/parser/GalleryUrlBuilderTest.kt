package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryUrlBuilderTest {
    private val e = GalleryUrlBuilder()
    private val ex = GalleryUrlBuilder("https://exhentai.org")

    @Test
    fun homeAndPagingUrls() {
        assertEquals("https://e-hentai.org/", e.home())
        assertEquals("https://e-hentai.org/?page=2", e.home(page = 2))
        assertEquals("https://e-hentai.org/", GalleryUrlBuilder("https://e-hentai.org").home())
        assertEquals("https://exhentai.org/?page=1", ex.home(page = 1))
        assertThrows(IllegalArgumentException::class.java) { GalleryUrlBuilder("e-hentai.org/") }
    }

    @Test
    fun keywordAndTagUrlsEncodeSiteSyntax() {
        assertEquals(
            "https://e-hentai.org/?f_search=artist%3Afoo+bar",
            e.search(GallerySearchQuery(keyword = "artist:foo bar")),
        )
        assertEquals(
            "https://exhentai.org/?f_search=female%3Ahalo",
            ex.search(GallerySearchQuery(keyword = "  female:halo  ")),
        )
        assertEquals("https://e-hentai.org/", e.search(GallerySearchQuery(keyword = "   ")))
        assertEquals(
            "https://e-hentai.org/tag/female%3Asole+female",
            e.tag("female:sole female"),
        )
        assertEquals(
            "https://e-hentai.org/tag/female%3Asole+female/2",
            e.tag("female:sole female", page = 2),
        )
        assertThrows(IllegalArgumentException::class.java) { e.tag("  ") }
        assertThrows(IllegalArgumentException::class.java) { e.tag("tag", page = -1) }
    }

    @Test
    fun hiddenCategoriesTranslateToSiteFCatsMask() {
        // Site category bits from the search form: Misc=1, Doujinshi=2, Manga=4, Artist CG=8, Game CG=16,
        // Image Set=32, Cosplay=64, Asian Porn=128, Non-H=256, Western=512.
        val siteBits = mapOf(
            GalleryCategory.MISC to 1,
            GalleryCategory.DOUJINSHI to 2,
            GalleryCategory.MANGA to 4,
            GalleryCategory.ARTIST_CG to 8,
            GalleryCategory.GAME_CG to 16,
            GalleryCategory.IMAGE_SET to 32,
            GalleryCategory.COSPLAY to 64,
            GalleryCategory.ASIAN_PORN to 128,
            GalleryCategory.NON_H to 256,
            GalleryCategory.WESTERN to 512,
        )
        siteBits.forEach { (category, bit) ->
            assertEquals(bit, category.bit)
            assertEquals(
                "https://e-hentai.org/?f_cats=$bit",
                e.search(GallerySearchQuery(hiddenCategories = setOf(category))),
            )
        }
        assertEquals(
            "https://e-hentai.org/?f_cats=6",
            e.search(
                GallerySearchQuery(hiddenCategories = setOf(GalleryCategory.DOUJINSHI, GalleryCategory.MANGA)),
            ),
        )
        assertEquals(
            "https://e-hentai.org/?f_cats=1023",
            e.search(GallerySearchQuery(hiddenCategories = GalleryCategory.entries.toSet() - GalleryCategory.UNKNOWN)),
        )
        assertEquals("https://e-hentai.org/", e.search(GallerySearchQuery(hiddenCategories = setOf(GalleryCategory.UNKNOWN))))
    }

    @Test
    fun keywordCategoryAndPageCombineInDeterministicOrderWithoutSortParameter() {
        val url = e.search(
            GallerySearchQuery(
                keyword = "female:halo",
                hiddenCategories = setOf(GalleryCategory.ASIAN_PORN),
                page = 1,
            ),
        )
        assertEquals(
            "https://e-hentai.org/?f_cats=128&f_search=female%3Ahalo&page=1",
            url,
        )
        // The live site ignores `sort` on search (verified against the advsearch form on 2026-12-29),
        // so the builder must never emit an unsupported ordering parameter.
        val full = e.search(
            GallerySearchQuery(
                keyword = "x",
                hiddenCategories = setOf(GalleryCategory.MISC),
                advanceFlags = setOf(AdvanceSearchFlag.STO),
                minRating = 4,
                pageFrom = 10,
                pageTo = 50,
                page = 2,
            ),
        )
        assertFalse(full, full.contains("sort="))
        assertFalse(full, full.contains("f_sort="))
        assertFalse(full, full.contains("order="))
    }

    @Test
    fun advanceSearchFlagsRatingAndPageRangeFilters() {
        val url = e.search(
            GallerySearchQuery(
                page = 2,
                advanceFlags = setOf(AdvanceSearchFlag.STAGS, AdvanceSearchFlag.SNAME),
                minRating = 3,
                pageFrom = 10,
                pageTo = 50,
            ),
        )
        assertEquals(
            "https://e-hentai.org/?page=2&advsearch=1&f_sname=on&f_stags=on&f_sr=on&f_srdd=3&f_sp=on&f_spf=10&f_spt=50",
            url,
        )

        assertEquals(
            "https://e-hentai.org/?advsearch=1&f_sp=on&f_spf=5&f_spt=",
            e.search(GallerySearchQuery(pageFrom = 5)),
        )
        assertEquals(
            "https://e-hentai.org/?advsearch=1&f_sr=on&f_srdd=5",
            e.search(GallerySearchQuery(minRating = 5)),
        )

        val allFlags = AdvanceSearchFlag.entries.toSet()
        val allFlagsUrl = e.search(GallerySearchQuery(advanceFlags = allFlags))
        for (flag in AdvanceSearchFlag.entries) {
            assertTrue("missing ${flag.param}", allFlagsUrl.contains("${flag.param}=on"))
        }
        assertEquals(11, AdvanceSearchFlag.entries.size)
        assertThrows(IllegalArgumentException::class.java) { GallerySearchQuery(page = -1) }
        assertThrows(IllegalArgumentException::class.java) { GallerySearchQuery(minRating = 0) }
        assertThrows(IllegalArgumentException::class.java) { GallerySearchQuery(minRating = 6) }
        assertThrows(IllegalArgumentException::class.java) { GallerySearchQuery(pageFrom = -1) }
        assertThrows(IllegalArgumentException::class.java) { GallerySearchQuery(pageTo = -1) }
    }

    @Test
    fun dateJumpParametersAndFavoriteEndpoint() {
        assertEquals(
            "https://e-hentai.org/?jump=1d",
            e.search(GallerySearchQuery(dateJump = "jump=1d")),
        )
        assertEquals(
            "https://e-hentai.org/?page=1&seek=2026-12-21",
            e.search(GallerySearchQuery(page = 1, dateJump = "seek=2026-12-21")),
        )
        assertEquals(
            "https://exhentai.org/gallerypopups.php?gid=3101249&t=7fb0ea5a0e&act=addfav",
            ex.favoriteAdd(3101249, "7fb0ea5a0e"),
        )
        assertThrows(IllegalArgumentException::class.java) { GallerySearchQuery(dateJump = "jump=0d") }
        assertThrows(IllegalArgumentException::class.java) { GallerySearchQuery(dateJump = "seek=bad") }
        assertThrows(IllegalArgumentException::class.java) { e.favoriteAdd(0, "tok") }
        assertThrows(IllegalArgumentException::class.java) { e.favoriteAdd(1, " ") }
    }

    @Test
    fun galleryDetailUrlsAndValidation() {
        assertEquals("https://e-hentai.org/g/3101249/7fb0ea5a0e/", e.galleryDetail(3101249, "7fb0ea5a0e"))
        assertEquals("https://e-hentai.org/g/3101249/7fb0ea5a0e/?p=2", e.galleryDetail(3101249, "7fb0ea5a0e", previewPage = 2))
        assertEquals("https://e-hentai.org/g/3101249/7fb0ea5a0e/?hc=1", e.galleryDetail(3101249, "7fb0ea5a0e", allComments = true))
        assertEquals(
            "https://exhentai.org/g/3101249/7fb0ea5a0e/?p=2&hc=1",
            ex.galleryDetail(3101249, "7fb0ea5a0e", previewPage = 2, allComments = true),
        )
        assertThrows(IllegalArgumentException::class.java) { e.galleryDetail(0, "token") }
        assertThrows(IllegalArgumentException::class.java) { e.galleryDetail(1, "   ") }
        assertThrows(IllegalArgumentException::class.java) { e.galleryDetail(1, "bad/token") }
        assertThrows(IllegalArgumentException::class.java) { e.galleryDetail(1, "token", previewPage = -1) }
    }

    @Test
    fun showPageUrlsUseActiveBaseAndValidateToken() {
        assertEquals("https://e-hentai.org/s/0e82cbc893/1363978-1", e.showPage(1363978, "0e82cbc893", 1))
        assertEquals("https://exhentai.org/s/580290279b/2564406-8", ex.showPage(2564406, "580290279b", 8))
        assertThrows(IllegalArgumentException::class.java) { e.showPage(0, "0e82cbc893", 1) }
        assertThrows(IllegalArgumentException::class.java) { e.showPage(1, "short", 1) }
        assertThrows(IllegalArgumentException::class.java) { e.showPage(1, "0e82cbc89z", 1) }
        assertThrows(IllegalArgumentException::class.java) { e.showPage(1, "0e82cbc893", 0) }
    }

    @Test
    fun builderAgreesWithParsedFixtures() {
        val page = GalleryListParser.parse(readFixture("gallery_list_e_minimal.html")).successValue()
        val first = page.galleries.first()
        assertEquals(e.galleryDetail(first.gid, first.token), "https://e-hentai.org/g/${first.gid}/${first.token}/")
        assertEquals("https://e-hentai.org/g/1392268/7ff56437fa/", e.galleryDetail(first.gid, first.token))

        val fixtureNext = page.pagination.nextUrl!!
        assertEquals("https://e-hentai.org/?page=1&f_cats=767", fixtureNext)
        // f_cats=767 excludes every category except Non-H (site bit 0x100), which is the only
        // category left enabled in the fixture's search form.
        val hiddenExceptNonH = GalleryCategory.entries.toSet() - GalleryCategory.UNKNOWN - GalleryCategory.NON_H
        val built = e.search(
            GallerySearchQuery(hiddenCategories = hiddenExceptNonH, page = 1),
        )
        assertEquals("https://e-hentai.org/?f_cats=767&page=1", built)
        assertEquals(queryParams(fixtureNext), queryParams(built))

        val detail = GalleryDetailParser.parse(readFixture("gallery_detail.html")).successValue()
        assertEquals(
            "https://exhentai.org/g/3101249/7fb0ea5a0e/?p=1",
            ex.galleryDetail(detail.gid, detail.token, previewPage = 1),
        )
        val detailPagination = detail.preview!!.pagination
        assertTrue(detailPagination.hasNext)
        assertTrue(detailPagination.nextUrl!!.startsWith("https://exhentai.org/g/3101249/7fb0ea5a0e/?p="))
        assertEquals("?p=1", detailPagination.nextUrl!!.substringAfter("7fb0ea5a0e/"))
        assertFalse(detailPagination.isLastPage)
    }

    private fun queryParams(url: String): Map<String, String> {
        val query = url.substringAfter('?', "")
        if (query.isEmpty()) return emptyMap()
        return query.split('&').associate { pair ->
            val key = pair.substringBefore('=')
            val value = pair.substringAfter('=', "")
            key to value
        }
    }
}
