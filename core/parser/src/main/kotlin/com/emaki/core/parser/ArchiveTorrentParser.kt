package com.emaki.core.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

object ArchiveTorrentParser {
    private const val ARCHIVE_TYPE = "archive"
    private const val ARCHIVE_REQUEST_TYPE = "archive_request"
    private const val TORRENTS_TYPE = "gallery_torrents"
    private const val DOWNLOAD_TYPE = "archive_download"
    private val GP_PATTERN = Regex("([\\d,]+)\\s*GP\\b")
    private val CREDITS_PATTERN = Regex("([\\d,]+)\\s*Credits?\\b")
    private val WHITESPACE_PATTERN = Regex("\\s+")
    private val DO_HATH_PATTERN = Regex("do_hathdl\\('([^']+)'\\)")
    private const val DOWNLOAD_LINK_TEXT = "Click Here To Start Downloading"
    private val INSUFFICIENT_FUNDS_PHRASES = listOf(
        "not enough gp",
        "don't have enough gp",
        "do not have enough gp",
        "not enough credits",
        "don't have enough credits",
        "do not have enough credits",
        "not enough hath",
        "insufficient gp",
        "insufficient credits",
        "insufficient hath",
        "not enough gallery points",
        "your gp is insufficient",
    )
    private val LINK_EXPIRED_PHRASES = listOf(
        "link has expired",
        "link expired",
        "download link has expired",
        "download has expired",
        "archive has expired",
        "expired link",
        "this link is no longer valid",
        "key has expired",
        "invalid download key",
    )
    private val QUEUED_PHRASES = listOf(
        "currently being archived",
        "being archived",
        "archive is being prepared",
        "archive is being generated",
        "archive has been queued",
        "added to the queue",
        "in the queue",
        "queued for",
        "please check back",
        "check back later",
        "being processed",
        "will be available shortly",
        "please wait",
    )
    private val PREPARING_PHRASES = listOf(
        "locating archive server",
        "preparing file for download",
        "preparing your archive",
    )
    private val HATH_UNAVAILABLE_PHRASES = listOf(
        "must have a h@h client",
        "h@h client assigned to your account",
        "no h@h client",
    )
    private val PREPARING_URL_PATTERN = Regex("""https?://[^\s"'<>]+/archive/[^\s"'<>]+""")

    fun parseArchive(html: String): ParseResult<ArchivePageDto> {
        if (html.isBlank()) return ParseResult.Failure(ARCHIVE_TYPE, listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { return it }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ParseResult.Failure(ARCHIVE_TYPE, listOf("html"), e.message)
        }
        val db = doc.selectFirst("#db") ?: return ParseResult.Failure(ARCHIVE_TYPE, listOf("db"))
        val title = db.selectFirst("h1")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val fundsText = db.select("p").map { it.text() }.firstOrNull {
            it.contains("GP", ignoreCase = true) || it.contains("Credit", ignoreCase = true)
        }.orEmpty()
        val gp = GP_PATTERN.find(fundsText)?.groupValues?.get(1)?.let(ParserSupport::parseLongCount)
        val credits = CREDITS_PATTERN.find(fundsText)?.groupValues?.get(1)?.let(ParserSupport::parseLongCount)
        val directOptions = db.select("form").mapNotNull { form ->
            val dltypeInput = form.selectFirst("input[name=dltype]") ?: return@mapNotNull null
            val type = ArchiveDirectType.fromDltype(dltypeInput.attr("value")) ?: return@mapNotNull null
            val column = form.parent()
            ArchiveDirectOption(
                type = type,
                label = form.selectFirst("input[type=submit]")?.attr("value")?.trim()?.takeIf { it.isNotEmpty() },
                cost = column?.selectFirst("div")?.selectFirst("strong")?.text()?.trim()?.takeIf { it.isNotEmpty() },
                size = column?.selectFirst("p")?.selectFirst("strong")?.text()?.trim()?.takeIf { it.isNotEmpty() },
                actionUrl = form.attr("action").trim().takeIf { it.isNotEmpty() },
            )
        }
        val hathForm = db.selectFirst("form#hathdl_form")
        val hathFormAction = hathForm?.attr("action")?.trim()?.takeIf { it.isNotEmpty() }
        val hathOptions = hathForm?.let(::parseHathOptions).orEmpty()
        if (directOptions.isEmpty() && hathOptions.isEmpty()) {
            return ParseResult.Failure(ARCHIVE_TYPE, listOf("options"), db.text().take(200))
        }
        val actionUrl = directOptions.firstOrNull()?.actionUrl ?: hathFormAction
        return ParseResult.Success(
            ArchivePageDto(
                title = title,
                gid = ParserSupport.queryParam(actionUrl, "gid")?.toLongOrNull(),
                token = ParserSupport.queryParam(actionUrl, "token")?.takeIf { it.isNotEmpty() },
                gp = gp,
                credits = credits,
                directOptions = directOptions,
                hathFormAction = hathFormAction,
                hathOptions = hathOptions,
            ),
        )
    }

    fun parseArchiveDownloadUrl(html: String): ParseResult<String> {
        if (html.isBlank()) return ParseResult.Failure(DOWNLOAD_TYPE, listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { return it }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ParseResult.Failure(DOWNLOAD_TYPE, listOf("html"), e.message)
        }
        val anchor = doc.select("a[href]").firstOrNull {
            it.text().contains(DOWNLOAD_LINK_TEXT, ignoreCase = true)
        }
        val href = anchor?.attr("href")?.trim()?.takeIf { it.isNotEmpty() }
            ?: return ParseResult.Failure(DOWNLOAD_TYPE, listOf("download_url"))
        return ParseResult.Success(href)
    }

    /**
     * Classifies the response of an archive request or readiness poll: a ready download link,
     * a queued/preparing notice, insufficient GP/Credits/Hath, or an expired link. Unknown pages
     * return a failure with `missingFields = ["outcome"]` so callers can keep polling.
     */
    fun parseArchiveRequestState(html: String): ParseResult<ArchiveRequestState> {
        if (html.isBlank()) return ParseResult.Failure(ARCHIVE_REQUEST_TYPE, listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { return it }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ParseResult.Failure(ARCHIVE_REQUEST_TYPE, listOf("html"), e.message)
        }
        val href = doc.select("a[href]").firstOrNull {
            it.text().contains(DOWNLOAD_LINK_TEXT, ignoreCase = true)
        }?.attr("href")?.trim()?.takeIf { it.isNotEmpty() }
        if (href != null) return ParseResult.Success(ArchiveRequestState.Ready(href))
        val root = doc.selectFirst("#db") ?: doc.body()
        val text = root?.text().orEmpty().lowercase().replace(WHITESPACE_PATTERN, " ").trim()
        return when {
            HATH_UNAVAILABLE_PHRASES.any(text::contains) ->
                ParseResult.Success(ArchiveRequestState.HathUnavailable)
            INSUFFICIENT_FUNDS_PHRASES.any(text::contains) ->
                ParseResult.Success(ArchiveRequestState.InsufficientFunds)
            LINK_EXPIRED_PHRASES.any(text::contains) ->
                ParseResult.Success(ArchiveRequestState.LinkExpired)
            PREPARING_PHRASES.any(text::contains) -> {
                val pollUrl = extractPreparingUrl(doc, html)
                if (pollUrl != null) {
                    ParseResult.Success(ArchiveRequestState.Preparing(pollUrl))
                } else {
                    ParseResult.Success(ArchiveRequestState.Queued)
                }
            }
            QUEUED_PHRASES.any(text::contains) -> ParseResult.Success(ArchiveRequestState.Queued)
            else -> ParseResult.Failure(ARCHIVE_REQUEST_TYPE, listOf("outcome"), text.take(200))
        }
    }

    private fun extractPreparingUrl(doc: Document, html: String): String? {
        val anchor = doc.selectFirst("#continue a[href]") ?: doc.selectFirst("a[href*=/archive/]")
        val fromAnchor = anchor?.attr("href")?.trim()?.takeIf(::isHttpUrl)
        if (fromAnchor != null) return fromAnchor
        return PREPARING_URL_PATTERN.find(html)?.value?.trim()?.takeIf(::isHttpUrl)
    }

    private fun isHttpUrl(value: String): Boolean =
        value.startsWith("https://", ignoreCase = true) || value.startsWith("http://", ignoreCase = true)

    fun parseTorrents(html: String): ParseResult<GalleryTorrentsPage> {
        if (html.isBlank()) return ParseResult.Failure(TORRENTS_TYPE, listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { return it }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ParseResult.Failure(TORRENTS_TYPE, listOf("html"), e.message)
        }
        val container = doc.selectFirst("#torrentinfo")
            ?: return ParseResult.Failure(TORRENTS_TYPE, listOf("torrentinfo"))
        val title = container.selectFirst("h1")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val torrents = container.select("form").mapNotNull { form -> parseTorrentForm(form) }
        if (torrents.isEmpty()) return ParseResult.Empty
        return ParseResult.Success(GalleryTorrentsPage(title = title, torrents = torrents))
    }

    private fun parseHathOptions(hathForm: Element): List<ArchiveHathOption> {
        val table = hathForm.parent()?.selectFirst("table") ?: return emptyList()
        return table.select("td").mapNotNull { cell ->
            val paragraphs = cell.select("p")
            if (paragraphs.size < 2) return@mapNotNull null
            val first = paragraphs[0]
            val anchor = first.selectFirst("a")
            val key = DO_HATH_PATTERN.find(anchor?.attr("onclick").orEmpty())?.groupValues?.get(1)
            val label = first.text().trim()
            if (label.isEmpty()) return@mapNotNull null
            ArchiveHathOption(
                resolutionKey = key,
                label = label,
                size = paragraphs.getOrNull(1)?.text()?.trim()?.takeIf { it.isNotEmpty() },
                cost = paragraphs.getOrNull(2)?.text()?.trim()?.takeIf { it.isNotEmpty() },
                enabled = key != null,
            )
        }
    }

    private fun parseTorrentForm(form: Element): TorrentEntry? {
        val link = form.select("a[href]").firstOrNull { anchor ->
            val href = anchor.attr("href")
            href.contains(".torrent", ignoreCase = true) || href.contains("ehtracker.org/get/", ignoreCase = true)
        } ?: return null
        val torrentUrl = link.attr("href").trim().substringBefore('?').substringBefore('#')
        if (torrentUrl.isEmpty()) return null
        val title = link.text().trim().takeIf { it.isNotEmpty() } ?: return null
        val postedCell = labeledValue(form, "Posted")?.let { it.first to it.second }
        val posted = postedCell?.first?.takeIf { it.isNotEmpty() }
        val outdated = postedCell?.second?.select("span")?.any { span ->
            span.attr("style").replace(" ", "").contains("color:red", ignoreCase = true)
        } ?: false
        val hash = torrentUrl.substringAfterLast('/').removeSuffix(".torrent")
            .takeIf { it.length == 40 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F' } }
        return TorrentEntry(
            gtid = form.selectFirst("input[name=gtid]")?.attr("value")?.trim()?.toLongOrNull(),
            title = title,
            torrentUrl = torrentUrl,
            magnetUrl = hash?.let { "magnet:?xt=urn:btih:${it.lowercase()}" },
            postedAt = posted,
            size = labeledValue(form, "Size")?.first?.takeIf { it.isNotEmpty() },
            seeds = ParserSupport.parseCount(labeledValue(form, "Seeds")?.first),
            peers = ParserSupport.parseCount(labeledValue(form, "Peers")?.first),
            downloads = ParserSupport.parseCount(labeledValue(form, "Downloads")?.first),
            uploader = labeledValue(form, "Uploader")?.first?.takeIf { it.isNotEmpty() },
            isOutdated = outdated,
        )
    }

    private fun labeledValue(root: Element, label: String): Pair<String, Element>? {
        val labelSpan = root.select("span").firstOrNull {
            it.text().trim().equals("$label:", ignoreCase = true)
        } ?: return null
        val cell = labelSpan.parent() ?: return null
        val value = cell.text().trim().removePrefix(labelSpan.text().trim()).trim()
        return value to cell
    }
}
