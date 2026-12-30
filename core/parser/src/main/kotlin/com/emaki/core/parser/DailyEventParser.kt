package com.emaki.core.parser

import org.jsoup.Jsoup

data class DailyEventDto(
    val message: String,
    val exp: Int? = null,
    val credits: Int? = null,
)

/** Parses the site's `#eventpane` daily event (e.g. "You gain 35 EXP, 7 Credits!"). */
object DailyEventParser {
    private val EXP_PATTERN = Regex("""gain\s+([\d,]+)\s+EXP\b""", RegexOption.IGNORE_CASE)
    private val CREDITS_PATTERN = Regex("""([\d,]+)\s+Credits\b""", RegexOption.IGNORE_CASE)
    private val EXTRA_BLANK_LINES = Regex("""\n{2,}""")

    fun parse(html: String?): DailyEventDto? {
        if (html.isNullOrBlank()) return null
        val document = runCatching { Jsoup.parse(html) }.getOrNull() ?: return null
        val pane = document.getElementById("eventpane") ?: return null
        val paragraphs = pane.select("p")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
        val rawMessage = if (paragraphs.isNotEmpty()) {
            paragraphs.joinToString("\n")
        } else {
            pane.text().trim()
        }
        val message = EXTRA_BLANK_LINES.replace(rawMessage, "\n").trim()
        if (message.isEmpty()) return null
        val flat = pane.text()
        return DailyEventDto(
            message = message,
            exp = EXP_PATTERN.find(flat)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull(),
            credits = CREDITS_PATTERN.find(flat)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull(),
        )
    }
}
