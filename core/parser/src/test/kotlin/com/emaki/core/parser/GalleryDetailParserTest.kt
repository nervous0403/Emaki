package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryDetailParserTest {
    @Test
    fun parsesClassicDetailFixture() {
        val detail = GalleryDetailParser.parse(readFixture("gallery_detail.html")).successValue()

        assertEquals(3101249L, detail.gid)
        assertEquals("7fb0ea5a0e", detail.token)
        assertEquals("[DMM.com] Flower Knight Girl (event CG) 2022.11～", detail.title)
        assertEquals("[DMM.com] FLOWER KNIGHT GIRL ～X指定～ 2022.11～", detail.titleJpn)
        assertEquals(GalleryCategory.GAME_CG, detail.category)
        assertEquals("longshenadu", detail.uploader)
        assertEquals("2024-10-25 08:20", detail.postedAt)
        assertEquals("https://exhentai.org/g/3084561/231f9a7b85/", detail.parentUrl)
        assertEquals("Yes", detail.visible)
        assertEquals("Japanese", detail.language)
        assertEquals("172.2 MiB", detail.fileSize)
        assertEquals(838, detail.pageCount)
        assertEquals(2225, detail.favoriteCount)
        assertEquals(4.46, detail.rating!!, 0.0001)
        assertEquals(189, detail.ratingCount)
        assertFalse(detail.isFavorited)
        assertNull(detail.favoriteName)
        assertTrue(detail.thumbUrl!!.startsWith("https://s.exhentai.org/t/c7/8a/"))
        assertEquals(4596468L, detail.apiUid)
        assertEquals("71ecdd05c929c7fdcd61", detail.apiKey)

        assertEquals(5, detail.tags.size)
        assertEquals("parody", detail.tags[0].namespace)
        assertEquals(listOf("flower knight girl"), detail.tags[0].tags)
        val artistGroup = detail.tags.first { it.namespace == "artist" }
        assertEquals(10, artistGroup.tags.size)
        assertEquals("asanoha", artistGroup.tags.first())
        assertTrue(detail.simpleTags.contains("parody:flower knight girl"))
        assertTrue(detail.simpleTags.contains("other:mosaic censorship"))

        assertEquals(42, detail.previewPages)
        val preview = detail.preview
        assertNotNull(preview)
        preview!!
        assertEquals(PreviewMode.NORMAL, preview.mode)
        assertEquals(20, preview.items.size)
        val firstPreview = preview.items.first()
        assertEquals(1, firstPreview.pageNumber)
        assertEquals("https://exhentai.org/s/c78aece64f/3101249-1", firstPreview.pageUrl)
        assertEquals(
            "https://s.exhentai.org/t/c7/8a/c78aece64f667d3484456b98a9bb54890f35c30f-205668-960-640-jpg_l.jpg",
            firstPreview.imageUrl,
        )
        assertEquals(200, firstPreview.width)
        assertEquals(133, firstPreview.height)
        assertEquals(0, firstPreview.xOffset)
        assertEquals(0, firstPreview.yOffset)
        assertEquals("r18_112831_000.jpg", firstPreview.title)
        assertEquals(42, preview.pagination.totalPages)
        assertTrue(preview.pagination.hasNext)
    }

    @Test
    fun parsesNewDetailFixtureWithSpritePreview() {
        val detail = GalleryDetailParser.parse(readFixture("gallery_detail_new.html")).successValue()

        assertEquals(4391411L, detail.gid)
        assertEquals("775e342b18", detail.token)
        assertEquals("[Bronya/BronyaNAI] Hina | Blue Archive #57 (Patreon) [AI Generated]", detail.title)
        assertNull(detail.titleJpn)
        assertEquals(GalleryCategory.MISC, detail.category)
        assertEquals("ghung2k6", detail.uploader)
        assertEquals("2026-12-09 10:12", detail.postedAt)
        assertNull(detail.parentUrl)
        assertEquals("Yes", detail.visible)
        assertEquals("Japanese", detail.language)
        assertEquals("569.4 MiB", detail.fileSize)
        assertEquals(31, detail.pageCount)
        assertEquals(25, detail.favoriteCount)
        assertEquals(2.83, detail.rating!!, 0.0001)
        assertEquals(3, detail.ratingCount)
        assertFalse(detail.isFavorited)
        assertNull(detail.favoriteName)
        assertTrue(detail.thumbUrl!!.contains("78533-8nwlg5eh.webp"))
        assertEquals(-1L, detail.apiUid)
        assertEquals("341ba9d027ae772a1d4c", detail.apiKey)

        assertEquals(listOf("female", "male", "other"), detail.tags.map { it.namespace })
        assertEquals(listOf("halo", "sole female"), detail.tags[0].tags)
        assertTrue(detail.simpleTags.contains("other:ai generated"))

        assertEquals(2, detail.previewPages)
        val preview = detail.preview!!
        assertEquals(PreviewMode.NORMAL, preview.mode)
        assertEquals(20, preview.items.size)
        val second = preview.items[1]
        assertEquals(2, second.pageNumber)
        assertEquals("Hina2.png", second.title)
        assertEquals("https://e-hentai.org/s/071cd8b1cf/4391411-2", second.pageUrl)
        assertEquals("https://praogxqcch.hath.network/c2/mo4o9whuanxk6h1ah0/4391411-0.webp", second.imageUrl)
        assertEquals(200, second.width)
        assertEquals(292, second.height)
        assertEquals(200, second.xOffset)
        assertEquals(0, second.yOffset)
        val last = preview.items.last()
        assertEquals(20, last.pageNumber)
        assertEquals(3800, last.xOffset)
        assertEquals(2, preview.pagination.totalPages)
        assertTrue(preview.pagination.hasNext)
    }

    @Test
    fun restrictedAndUnavailablePagesAreReported() {
        assertEquals(
            ParseResult.Restricted(RestrictionReason.GALLERY_UNAVAILABLE),
            GalleryDetailParser.parse(readFixture("gallery_detail_unavailable.html")),
        )
        assertEquals(
            ParseResult.Restricted(RestrictionReason.LOGIN_REQUIRED),
            GalleryDetailParser.parse(readFixture("restricted_login.html")),
        )
        assertEquals(
            ParseResult.Restricted(RestrictionReason.CAPTCHA),
            GalleryDetailParser.parse(readFixture("restricted_captcha.html")),
        )
        val offensive = "<html><body><p>(And if you choose to ignore this warning, you lose all rights to " +
            "complain about it in the future.)</p></body></html>"
        assertEquals(
            ParseResult.Restricted(RestrictionReason.CONTENT_RESTRICTED),
            GalleryDetailParser.parse(offensive),
        )
    }

    @Test
    fun malformedAndErrorPagesReturnFailureWithMissingPaths() {
        val blank = GalleryDetailParser.parse(" ").failureValue()
        assertEquals("gallery_detail", blank.pageType)
        assertEquals(listOf("html"), blank.missingFields)

        val malformed = GalleryDetailParser.parse("<html><body>garbage</body></html>").failureValue()
        assertEquals("gallery_detail", malformed.pageType)
        assertEquals(listOf("gid", "token"), malformed.missingFields)

        val errorPage = """
            <html><body>
            <div class="d">
            <p>This gallery has been removed</p>
            </div>
            </body></html>
        """.trimIndent()
        val error = GalleryDetailParser.parse(errorPage).failureValue()
        assertEquals("gallery_detail", error.pageType)
        assertEquals(listOf("gid", "token"), error.missingFields)
        assertEquals("This gallery has been removed", error.detail)
    }
}
