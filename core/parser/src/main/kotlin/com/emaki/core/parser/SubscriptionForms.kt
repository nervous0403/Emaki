package com.emaki.core.parser

/** Ordered form fields for the site's My Tags (`/mytags`) add/remove actions. */
object SubscriptionForms {
    fun addWatchedTag(tagName: String): List<Pair<String, String>> {
        val name = tagName.trim()
        require(name.isNotEmpty()) { "tagName must not be blank" }
        return listOf(
            "usertag_action" to "add",
            "tagname_new" to name,
            "tagwatch_new" to "on",
            "tagcolor_new" to "",
            "tagweight_new" to DEFAULT_WATCH_WEIGHT.toString(),
            "usertag_target" to "0",
        )
    }

    fun removeTag(siteTagId: Long, weight: Int): List<Pair<String, String>> {
        require(siteTagId > 0) { "siteTagId must be > 0" }
        return listOf(
            "usertag_action" to "mass",
            "tagname_new" to "",
            "tagcolor_new" to "",
            "tagweight_new" to weight.toString(),
            "modify_usertags[]" to siteTagId.toString(),
            "usertag_target" to "0",
        )
    }

    private const val DEFAULT_WATCH_WEIGHT = 10
}
