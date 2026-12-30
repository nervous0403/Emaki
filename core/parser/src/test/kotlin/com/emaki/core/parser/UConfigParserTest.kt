package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UConfigParserTest {
    @Test
    fun parsesUconfigPageSectionsFieldsAndSelectionState() {
        val page = UConfigParser.parse(readFixture("uconfig_page.html")).successValue()

        assertEquals(20, page.sections.size)
        assertEquals(
            listOf(
                "Image Load Settings",
                "Image Size Settings",
                "Gallery Name Display",
                "Archiver Settings",
                "Front Page / Search Settings",
                "Optional UI Elements",
                "Favorites",
                "Search Result Count",
                "Thumbnail Settings",
                "Thumbnail Scaling",
                "Ratings",
                "Tag Watching Threshold",
                "Tag Filtering Threshold",
                "Show Filtered Removal Count",
                "Excluded Languages",
                "Excluded Uploaders",
                "Viewport Override",
                "Gallery Comments",
                "Gallery Tags",
                "Gallery Page Numbering",
            ),
            page.sections.map { it.title },
        )
        val imageLoad = page.sections.first()
        assertEquals("imgload", imageLoad.anchor)
        assertEquals(
            "Do you wish to load images through the Hentai@Home Network, if available?",
            imageLoad.items.first().prompt,
        )

        val uh = page.field("uh") ?: error("uh field missing")
        assertEquals(UConfigFieldType.RADIO, uh.type)
        assertEquals("0", uh.value)
        assertEquals(4, uh.options.size)
        val recommended = uh.options.first()
        assertEquals("0", recommended.value)
        assertEquals("Any client (Recommended)", recommended.label)
        assertTrue(recommended.selected)
        assertFalse(recommended.disabled)
        assertTrue(uh.options.first { it.value == "2" }.disabled)
        assertTrue(uh.options.first { it.value == "3" }.disabled)

        val country = page.field("co") ?: error("co field missing")
        assertEquals(UConfigFieldType.SELECT, country.type)
        assertEquals("", country.value)
        assertEquals(253, country.options.size)
        assertEquals("Auto-Detect", country.options.first().label)
        assertTrue(country.options.first().selected)

        val imageSize = page.field("xr") ?: error("xr field missing")
        assertEquals(UConfigFieldType.RADIO, imageSize.type)
        assertEquals("0", imageSize.value)
        assertEquals(6, imageSize.options.size)
        assertEquals("0", page.value("rx"))
        assertEquals("0", page.value("ry"))

        assertEquals("0", page.value("tl"))
        assertEquals("0", page.value("ar"))
        assertEquals("1", page.value("dm"))
        assertEquals("0", page.value("pp"))
        assertEquals("0", page.value("fs"))
        assertEquals("0", page.value("rc"))
        assertEquals("1", page.value("lt"))
        assertEquals("1", page.value("ts"))
        assertEquals("0", page.value("tr"))
        assertEquals("0", page.value("wt"))
        assertEquals("0", page.value("ft"))
        assertEquals("2", page.value("cs"))
        assertEquals("1", page.value("sc"))
        assertEquals("1", page.value("tb"))
        assertEquals("1", page.value("pn"))

        val favoritesSection = page.sections.first { it.title == "Favorites" }
        assertEquals("favorites", favoritesSection.anchor)
        val favoriteFields = favoritesSection.items.flatMap { it.fields }.filter { it.name.startsWith("favorite_") }
        assertEquals(10, favoriteFields.size)
        assertEquals("Favorites 0", page.value("favorite_0"))
        assertEquals("Favorites 9", page.value("favorite_9"))

        val excludedUploaders = page.field("xu") ?: error("xu field missing")
        assertEquals(UConfigFieldType.TEXTAREA, excludedUploaders.type)
        assertEquals("", excludedUploaders.value)
        assertTrue(page.fields.any { it.type == UConfigFieldType.CHECKBOX })
        assertNull(page.field("cs")?.checked)
        assertNotNull(page.sections.first { it.title == "Excluded Languages" }.anchor)
    }

    @Test
    fun restrictedAndMalformedUconfigPages() {
        assertEquals(
            ParseResult.Restricted(RestrictionReason.LOGIN_REQUIRED),
            UConfigParser.parse(readFixture("restricted_login.html")),
        )

        val blank = UConfigParser.parse(" ").failureValue()
        assertEquals("uconfig", blank.pageType)
        assertEquals(listOf("html"), blank.missingFields)

        val noSections = UConfigParser.parse("<html><body><div id=\"db\">x</div></body></html>").failureValue()
        assertEquals("uconfig", noSections.pageType)
        assertEquals(listOf("sections"), noSections.missingFields)

        val noFields = UConfigParser.parse("<html><body><h2>Only Heading</h2></body></html>").failureValue()
        assertEquals("uconfig", noFields.pageType)
        assertEquals(listOf("fields"), noFields.missingFields)
    }
}
