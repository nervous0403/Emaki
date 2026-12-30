package com.emaki.domain.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteFolderRulesTest {
    @Test
    fun normalizeNameTrimsWhitespace() {
        assertEquals("待读", FavoriteFolderRules.normalizeName("  待读  "))
        assertEquals("", FavoriteFolderRules.normalizeName("   "))
    }

    @Test
    fun isValidNameAcceptsOneToTwentyCharacters() {
        assertTrue(FavoriteFolderRules.isValidName("读"))
        assertTrue(FavoriteFolderRules.isValidName("  待读  "))
        assertTrue(FavoriteFolderRules.isValidName("a".repeat(20)))
        assertFalse(FavoriteFolderRules.isValidName(""))
        assertFalse(FavoriteFolderRules.isValidName("   "))
        assertFalse(FavoriteFolderRules.isValidName("a".repeat(21)))
    }
}
