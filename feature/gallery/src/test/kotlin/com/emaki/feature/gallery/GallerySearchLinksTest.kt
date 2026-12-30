package com.emaki.feature.gallery

import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.EmptyTagTranslations
import org.junit.Assert.assertEquals
import org.junit.Test

class GallerySearchLinksTest {
    @Test
    fun uploaderQueryStripsAtPrefixAndQuotesWhitespace() {
        assertEquals("uploader:aoi", uploaderSearchQuery("@aoi"))
        assertEquals("uploader:aoi", uploaderSearchQuery("  @aoi  "))
        assertEquals("uploader:\"john doe\"", uploaderSearchQuery("john doe"))
        assertEquals("", uploaderSearchQuery("   "))
        assertEquals("", uploaderSearchQuery("@"))
    }

    @Test
    fun tagQueryKeepsNamespaceAndQuotesValuesWithSpaces() {
        assertEquals("female:glasses", tagSearchQuery("female", "glasses"))
        assertEquals("\"full color\"", tagSearchQuery("", "full color"))
        assertEquals("other:\"full color\"", tagSearchQuery("other", "full color"))
        assertEquals("", tagSearchQuery("female", "  "))
    }

    @Test
    fun previewTagSearchQuerySplitsNamespaceAndQuotesSpaces() {
        assertEquals("language:chinese", searchQueryFromPreviewTag("language:chinese"))
        assertEquals("female:\"big breasts\"", searchQueryFromPreviewTag("female:big breasts"))
        assertEquals("\"full color\"", searchQueryFromPreviewTag("full color"))
        assertEquals("", searchQueryFromPreviewTag("   "))
    }

    @Test
    fun tagDefinitionUrlStripsNamespaceAndUnderscoresSpaces() {
        assertEquals("https://ehwiki.org/wiki/glasses", tagDefinitionUrl("female:glasses"))
        assertEquals("https://ehwiki.org/wiki/big_breasts", tagDefinitionUrl("female:big breasts"))
        assertEquals("https://ehwiki.org/wiki/full_color", tagDefinitionUrl("full color"))
    }

    @Test
    fun tagDisplayLabelFollowsModeAndFallsBackToOriginal() {
        assertEquals("glasses", tagDisplayLabel("female", "glasses", FakeTagTranslations, TagDisplayMode.ENGLISH))
        assertEquals("眼镜", tagDisplayLabel("female", "glasses", FakeTagTranslations, TagDisplayMode.CHINESE))
        assertEquals("眼镜(glasses)", tagDisplayLabel("female", "glasses", FakeTagTranslations, TagDisplayMode.BOTH))
        assertEquals("unknown", tagDisplayLabel("female", "unknown", FakeTagTranslations, TagDisplayMode.CHINESE))
        assertEquals("unknown", tagDisplayLabel("female", "unknown", FakeTagTranslations, TagDisplayMode.BOTH))
        assertEquals("glasses", tagDisplayLabel("female", "glasses", EmptyTagTranslations, TagDisplayMode.CHINESE))
        assertEquals("glasses", tagDisplayLabel("female", "glasses", EmptyTagTranslations, TagDisplayMode.BOTH))
    }

    @Test
    fun tagDisplayTitleFollowsModeAndKeepsOriginalFallback() {
        assertEquals("female:glasses", tagDisplayTitle("female", "glasses", FakeTagTranslations, TagDisplayMode.ENGLISH))
        assertEquals("女性:眼镜", tagDisplayTitle("female", "glasses", FakeTagTranslations, TagDisplayMode.CHINESE))
        assertEquals(
            "女性:眼镜(female:glasses)",
            tagDisplayTitle("female", "glasses", FakeTagTranslations, TagDisplayMode.BOTH),
        )
        assertEquals("女性:unknown", tagDisplayTitle("female", "unknown", FakeTagTranslations, TagDisplayMode.CHINESE))
        assertEquals(
            "女性:unknown(female:unknown)",
            tagDisplayTitle("female", "unknown", FakeTagTranslations, TagDisplayMode.BOTH),
        )
        assertEquals(
            "female:unknown",
            tagDisplayTitle("female", "unknown", EmptyTagTranslations, TagDisplayMode.CHINESE),
        )
        assertEquals(
            "female:unknown",
            tagDisplayTitle("female", "unknown", EmptyTagTranslations, TagDisplayMode.BOTH),
        )
        assertEquals(
            "female:unknown",
            tagDisplayTitle("female", "unknown", EmptyTagTranslations, TagDisplayMode.ENGLISH),
        )
    }
}
