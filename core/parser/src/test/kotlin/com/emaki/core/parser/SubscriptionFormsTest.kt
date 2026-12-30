package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SubscriptionFormsTest {
    @Test
    fun addWatchedTagBuildsOrderedMyTagsForm() {
        assertEquals(
            listOf(
                "usertag_action" to "add",
                "tagname_new" to "language:chinese",
                "tagwatch_new" to "on",
                "tagcolor_new" to "",
                "tagweight_new" to "10",
                "usertag_target" to "0",
            ),
            SubscriptionForms.addWatchedTag("  language:chinese  "),
        )
        assertThrows(IllegalArgumentException::class.java) { SubscriptionForms.addWatchedTag("   ") }
    }

    @Test
    fun removeTagBuildsMassDeleteFormWithWeight() {
        assertEquals(
            listOf(
                "usertag_action" to "mass",
                "tagname_new" to "",
                "tagcolor_new" to "",
                "tagweight_new" to "10",
                "modify_usertags[]" to "3437",
                "usertag_target" to "0",
            ),
            SubscriptionForms.removeTag(siteTagId = 3437L, weight = 10),
        )
        assertThrows(IllegalArgumentException::class.java) {
            SubscriptionForms.removeTag(siteTagId = 0L, weight = 0)
        }
    }
}
