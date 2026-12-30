package com.emaki.core.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

object UserTagsParser {
    private const val PAGE_TYPE = "user_tags"
    private val API_UID_PATTERN = Regex("var\\s+apiuid\\s*=\\s*(\\d+)")
    private val API_KEY_PATTERN = Regex("var\\s+apikey\\s*=\\s*\"([^\"]*)\"")

    fun parse(html: String): ParseResult<UserTagsPage> {
        if (html.isBlank()) return ParseResult.Failure(PAGE_TYPE, listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { return it }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ParseResult.Failure(PAGE_TYPE, listOf("html"), e.message)
        }
        val outer = doc.selectFirst("#usertags_outer")
            ?: return ParseResult.Failure(PAGE_TYPE, listOf("usertags_outer"))
        val tagSets = doc.selectFirst("#tagset_outer select")?.select("option")?.mapNotNull { option ->
            val id = option.attr("value").trim().toIntOrNull() ?: return@mapNotNull null
            TagSetOption(id = id, name = option.text().trim(), selected = option.hasAttr("selected"))
        }.orEmpty()
        val tags = outer.children().mapNotNull { row -> parseTag(row) }
        return ParseResult.Success(
            UserTagsPage(
                tagSets = tagSets,
                selectedTagSet = tagSets.firstOrNull { it.selected }?.id ?: tagSets.firstOrNull()?.id,
                tagSetEnabled = doc.getElementById("tagset_enable")?.hasAttr("checked") == true,
                tagSetColor = doc.getElementById("tagcolor")?.attr("value")?.trim()?.takeIf { it.isNotEmpty() },
                tags = tags,
                apiUid = API_UID_PATTERN.find(html)?.groupValues?.get(1)?.toLongOrNull(),
                apiKey = API_KEY_PATTERN.find(html)?.groupValues?.get(1)?.takeIf { it.isNotBlank() },
            ),
        )
    }

    private fun parseTag(row: Element): UserTagDto? {
        val id = row.id().removePrefix("usertag_").toLongOrNull()?.takeIf { it > 0 } ?: return null
        val fullName = row.getElementById("tagpreview_$id")?.attr("title")?.trim()?.takeIf { it.isNotEmpty() }
            ?: row.selectFirst("a[href*=/tag/]")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null
        val namespace: String?
        val tag: String
        if (fullName.contains(':')) {
            namespace = fullName.substringBefore(':').trim().takeIf { it.isNotEmpty() }
            tag = fullName.substringAfter(':').trim()
        } else {
            namespace = null
            tag = fullName
        }
        return UserTagDto(
            id = id,
            name = fullName,
            namespace = namespace,
            tag = tag,
            watched = row.getElementById("tagwatch_$id")?.hasAttr("checked") == true,
            hidden = row.getElementById("taghide_$id")?.hasAttr("checked") == true,
            weight = row.getElementById("tagweight_$id")?.attr("value")?.trim()?.toIntOrNull() ?: 0,
            color = row.getElementById("tagcolor_$id")?.attr("value")?.trim()?.takeIf { it.isNotEmpty() },
        )
    }
}
