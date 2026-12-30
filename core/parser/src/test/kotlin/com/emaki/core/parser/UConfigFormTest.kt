package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UConfigFormTest {
    private val page = UConfigParser.parse(readFixture("uconfig_page.html")).successValue()

    @Test
    fun favoriteFolderNamesExtractsTenNamedFolders() {
        val names = page.favoriteFolderNames()

        assertEquals((0..9).toList(), names.keys.sorted())
        assertEquals("Favorites 0", names[0])
        assertEquals("Favorites 9", names[9])
    }

    @Test
    fun buildPreservesSelectedOptionsAndOverridesSingleFavoriteName() {
        val form = UConfigForm.build(page, overrides = mapOf("favorite_3" to "待读"))

        assertEquals(1, form.count { it.first == "favorite_3" })
        assertTrue(form.contains("favorite_3" to "待读"))
        assertTrue(form.contains("favorite_0" to "Favorites 0"))
        assertTrue(form.contains("favorite_9" to "Favorites 9"))
        assertTrue(form.contains("uh" to "0"))
        assertTrue(form.contains("co" to ""))
        assertTrue(form.contains("xu" to ""))
        assertTrue(form.contains("xn_0" to "on"))
        assertTrue(form.contains("fs" to "0"))
        assertTrue(form.contains("apply" to "Apply"))
        assertEquals("apply", form.last().first)

        // Unchecked checkboxes are omitted, matching browser form submission.
        assertFalse(form.any { it.first == "xl_1024" })
        // Radio groups contribute exactly one selected value.
        assertEquals(1, form.count { it.first == "uh" })
        assertEquals(1, form.count { it.first == "fs" })
        assertTrue(form.none { it.first == "profile_action" || it.first == "profile_set" })
    }

    @Test
    fun buildAppendsNewOverrideKeysBeforeApply() {
        val form = UConfigForm.build(page, overrides = mapOf("extra" to "1"))

        assertEquals(1, form.count { it.first == "extra" })
        assertTrue(form.contains("extra" to "1"))
        assertEquals("apply", form.last().first)
    }
}
