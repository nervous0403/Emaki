package com.emaki.domain.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveImportRulesTest {
    @Test
    fun supportedAndUnsupportedArchiveNamesFollowO06Decision() {
        assertTrue(ArchiveImportRules.isSupportedArchiveName("book.cbz"))
        assertTrue(ArchiveImportRules.isSupportedArchiveName("C:/Downloads/BOOK.ZIP"))
        assertFalse(ArchiveImportRules.isSupportedArchiveName("book.7z"))
        assertTrue(ArchiveImportRules.isUnsupportedArchiveName("book.7z"))
        assertTrue(ArchiveImportRules.isUnsupportedArchiveName("book.rar"))
        assertFalse(ArchiveImportRules.isSupportedArchiveName("page_001.jpg"))
        assertFalse(ArchiveImportRules.isSupportedArchiveName("comic"))
    }

    @Test
    fun safeEntryNamesRejectTraversalAbsoluteWindowsAndNul() {
        assertTrue(ArchiveImportRules.isSafeEntryName("page_001.jpg"))
        assertTrue(ArchiveImportRules.isSafeEntryName("chapter 1/page_002.png"))
        assertTrue(ArchiveImportRules.isSafeEntryName("folder/"))
        assertTrue(ArchiveImportRules.isSafeEntryName("ComicInfo.xml"))

        assertFalse(ArchiveImportRules.isSafeEntryName("../evil.jpg"))
        assertFalse(ArchiveImportRules.isSafeEntryName("a/../../evil.jpg"))
        assertFalse(ArchiveImportRules.isSafeEntryName("/absolute.jpg"))
        assertFalse(ArchiveImportRules.isSafeEntryName("\\\\server\\share\\page.jpg"))
        assertFalse(ArchiveImportRules.isSafeEntryName("sub\\page.jpg"))
        assertFalse(ArchiveImportRules.isSafeEntryName("C:/windows/page.jpg"))
        assertFalse(ArchiveImportRules.isSafeEntryName("page\u0000.jpg"))
        assertFalse(ArchiveImportRules.isSafeEntryName(""))
        assertFalse(ArchiveImportRules.isSafeEntryName("   "))
        assertFalse(ArchiveImportRules.isSafeEntryName("./page.jpg"))
        assertFalse(ArchiveImportRules.isSafeEntryName("a//b.jpg"))
        assertFalse(ArchiveImportRules.isSafeEntryName("/"))
    }

    @Test
    fun detectsImageExtensionsFromMagicBytesOnly() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00)
        val gif = "GIF89a".toByteArray() + byteArrayOf(1, 2)
        val webp = "RIFF".toByteArray() + byteArrayOf(0, 0, 0, 0) + "WEBP".toByteArray() + byteArrayOf(1)
        val text = "<html>not an image</html>".toByteArray()

        assertEquals("jpg", ArchiveImportRules.detectImageExtension(jpeg))
        assertEquals("png", ArchiveImportRules.detectImageExtension(png))
        assertEquals("gif", ArchiveImportRules.detectImageExtension(gif))
        assertEquals("webp", ArchiveImportRules.detectImageExtension(webp))
        assertNull(ArchiveImportRules.detectImageExtension(text))
        assertNull(ArchiveImportRules.detectImageExtension(byteArrayOf()))
        assertNull(ArchiveImportRules.detectImageExtension("RIFF".toByteArray() + ByteArray(8)))
    }

    @Test
    fun imageEntryNamesAcceptCommonExtensionsOnly() {
        assertTrue(ArchiveImportRules.isImageEntryName("page_001.JPG"))
        assertTrue(ArchiveImportRules.isImageEntryName("a/b/page.jpeg"))
        assertTrue(ArchiveImportRules.isImageEntryName("page.png"))
        assertTrue(ArchiveImportRules.isImageEntryName("page.webp"))
        assertTrue(ArchiveImportRules.isImageEntryName("page.gif"))
        assertFalse(ArchiveImportRules.isImageEntryName("page.bmp"))
        assertFalse(ArchiveImportRules.isImageEntryName("ComicInfo.xml"))
        assertFalse(ArchiveImportRules.isImageEntryName("page.jpg.txt"))
    }

    @Test
    fun comicInfoEntryMatchesCaseInsensitivelyAtAnyFolder() {
        assertTrue(ArchiveImportRules.isComicInfoEntry("ComicInfo.xml"))
        assertTrue(ArchiveImportRules.isComicInfoEntry("folder/comicinfo.XML"))
        assertFalse(ArchiveImportRules.isComicInfoEntry("notcomicinfo.xml"))
    }

    @Test
    fun pageNamesSortNaturally() {
        val names = listOf("page_10.jpg", "page_2.jpg", "page_1.jpg", "page_002.jpg", "cover.jpg")
        val sorted = ArchiveImportRules.sortPageNames(names)
        assertEquals(
            listOf("cover.jpg", "page_1.jpg", "page_2.jpg", "page_002.jpg", "page_10.jpg"),
            sorted,
        )
        val folder = listOf("ch1/10.jpg", "ch1/2.jpg", "ch1/1.jpg")
        assertEquals(listOf("ch1/1.jpg", "ch1/2.jpg", "ch1/10.jpg"), ArchiveImportRules.sortPageNames(folder))
    }

    @Test
    fun titleFallsBackToFileNameWithoutExtensionOrDefault() {
        assertEquals("[Group] Moon Library", ArchiveImportRules.titleFromFileName("[Group] Moon Library.cbz"))
        assertEquals("archive", ArchiveImportRules.titleFromFileName("C:/tmp/archive.ZIP"))
        assertEquals("comic", ArchiveImportRules.titleFromFileName("comic"))
        assertEquals(ArchiveImportRules.DEFAULT_IMPORT_TITLE, ArchiveImportRules.titleFromFileName(".cbz"))
        assertEquals(ArchiveImportRules.DEFAULT_IMPORT_TITLE, ArchiveImportRules.titleFromFileName("  .zip"))
    }

    @Test
    fun parsesComicInfoTitleWriterAndGenres() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <ComicInfo>
              <Title>Moon &amp; Library</Title>
              <Writer><![CDATA[Aoi & Co]]></Writer>
              <Genre>Romance, Fantasy; Slice of Life</Genre>
            </ComicInfo>
        """.trimIndent()
        val metadata = ArchiveImportRules.parseComicInfo(xml)
        assertEquals("Moon & Library", metadata.title)
        assertEquals("Aoi & Co", metadata.writer)
        assertEquals(listOf("Romance", "Fantasy", "Slice of Life"), metadata.genres)
    }

    @Test
    fun parseComicInfoReturnsEmptyMetadataForMissingOrBlankInput() {
        assertEquals(ArchiveMetadata(), ArchiveImportRules.parseComicInfo(null))
        assertEquals(ArchiveMetadata(), ArchiveImportRules.parseComicInfo("   "))
        assertEquals(ArchiveMetadata(), ArchiveImportRules.parseComicInfo("<ComicInfo></ComicInfo>"))
        val partial = ArchiveImportRules.parseComicInfo("<ComicInfo><Title> Only Title </Title></ComicInfo>")
        assertEquals(ArchiveMetadata(title = "Only Title"), partial)
    }

    @Test
    fun localGidBaseStaysFarAboveSiteGidsAndTokenPrefixIsDistinct() {
        assertTrue(ArchiveImportRules.LOCAL_GID_BASE > 1_000_000_000_000L)
        assertEquals("local_10000000000001", ArchiveImportRules.LOCAL_TOKEN_PREFIX + (ArchiveImportRules.LOCAL_GID_BASE + 1))
    }
}
