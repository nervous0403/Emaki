package com.emaki.domain.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionTagRulesTest {
    @Test
    fun normalizeNameTrimsWhitespace() {
        assertEquals("language:chinese", SubscriptionTagRules.normalizeName("  language:chinese  "))
        assertEquals("", SubscriptionTagRules.normalizeName("   "))
    }

    @Test
    fun isValidNameAcceptsNonBlankNamesUpToOneHundredCharacters() {
        assertTrue(SubscriptionTagRules.isValidName("language:chinese"))
        assertTrue(SubscriptionTagRules.isValidName("  artist:someone  "))
        assertTrue(SubscriptionTagRules.isValidName("a".repeat(100)))
        assertFalse(SubscriptionTagRules.isValidName(""))
        assertFalse(SubscriptionTagRules.isValidName("   "))
        assertFalse(SubscriptionTagRules.isValidName("a".repeat(101)))
    }
}
