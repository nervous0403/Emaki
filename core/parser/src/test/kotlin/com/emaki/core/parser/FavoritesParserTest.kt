package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoritesParserTest {
    @Test
    fun parsesFavoritesFixtureFoldersOrderPaginationAndGalleries() {
        val page = FavoritesParser.parse(readFixture("favorites_list.html")).successValue()

        assertEquals(10, page.folders.size)
        assertEquals((0..9).toList(), page.folders.map { it.index })
        val firstFolder = page.folders.first()
        assertEquals("Favorites 0", firstFolder.name)
        assertEquals(67, firstFolder.count)
        assertTrue(firstFolder.isSelected)
        assertEquals("https://e-hentai.org/favorites.php?favcat=0", firstFolder.url)
        assertEquals(9, page.folders[1].count)
        assertFalse(page.folders[1].isSelected)
        assertEquals(2, page.folders[9].count)
        assertEquals(0, page.selectedFolder)
        assertEquals(FavoriteOrder.FAVORITED, page.order)

        assertEquals(50, page.galleries.size)
        val gallery = page.galleries.first()
        assertEquals(2954138L, gallery.gid)
        assertEquals("d6acae440f", gallery.token)
        assertTrue(gallery.title.startsWith("Baalbuddy"))
        assertEquals(GalleryCategory.MANGA, gallery.category)
        assertEquals("kaoji0620", gallery.uploader)
        assertEquals("2024-06-16 16:00", gallery.postedAt)
        assertEquals(39, gallery.pageCount)
        assertEquals(4.5, gallery.rating!!, 0.0001)
        assertEquals(250, gallery.thumbWidth)
        assertEquals(251, gallery.thumbHeight)
        assertTrue(gallery.thumbUrl!!.startsWith("https://ehgt.org/"))
        assertTrue(gallery.tags.contains("language:chinese"))
        assertTrue(gallery.tags.contains("language:translated"))
        assertTrue(gallery.tags.contains("artist:baalbuddy"))
        assertEquals(2301191L, page.galleries.last().gid)

        val pagination = page.pagination
        assertEquals("https://e-hentai.org/favorites.php?favcat=0&next=2301191-1622386290", pagination.nextUrl)
        assertEquals("https://e-hentai.org/favorites.php?favcat=0&prev=1-0", pagination.lastUrl)
        assertNull(pagination.prevUrl)
        assertTrue(pagination.hasNext)
    }

    @Test
    fun emptyFolderKeepsFolderBarAndOrder() {
        val page = FavoritesParser.parse(readFixture("favorites_empty.html")).successValue()

        assertEquals(10, page.folders.size)
        assertTrue(page.folders.all { it.count == 0 })
        assertEquals(0, page.selectedFolder)
        assertEquals(FavoriteOrder.FAVORITED, page.order)
        assertTrue(page.galleries.isEmpty())
        assertFalse(page.pagination.hasNext)
        assertTrue(page.pagination.isLastPage)
    }

    @Test
    fun loginRequiredPageIsRestrictedNotMistakenForEmpty() {
        assertEquals(
            ParseResult.Restricted(RestrictionReason.LOGIN_REQUIRED),
            FavoritesParser.parse(readFixture("favorites_login_required.html")),
        )
        assertEquals(
            ParseResult.Restricted(RestrictionReason.CAPTCHA),
            FavoritesParser.parse(readFixture("restricted_captcha.html")),
        )
    }

    @Test
    fun malformedHtmlReturnsFailureWithoutCrashing() {
        val blank = FavoritesParser.parse("   ").failureValue()
        assertEquals("favorites", blank.pageType)
        assertEquals(listOf("html"), blank.missingFields)

        val noFolders = FavoritesParser.parse("<html><body><div class=\"ido\"><h1>Favorites</h1></div></body></html>")
            .failureValue()
        assertEquals("favorites", noFolders.pageType)
        assertEquals(listOf("folders"), noFolders.missingFields)

        val foldersOnly = buildString {
            append("<html><body><div class=\"ido\"><div class=\"nosel\">")
            repeat(10) { index ->
                append(
                    "<div class=\"fp\" onclick=\"document.location='https://e-hentai.org/favorites.php?favcat=$index'\">" +
                        "<div>0</div><div class=\"i\"></div><div>Favorites $index</div></div>",
                )
            }
            append("</div></div></body></html>")
        }
        val missingList = FavoritesParser.parse(foldersOnly).failureValue()
        assertEquals("favorites", missingList.pageType)
        assertEquals(listOf("itg"), missingList.missingFields)
    }
}
