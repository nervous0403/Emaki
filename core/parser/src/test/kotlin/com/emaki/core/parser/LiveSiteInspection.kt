package com.emaki.core.parser

import java.net.InetSocketAddress
import java.net.ProxySelector
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import kotlin.system.exitProcess

private const val USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/118.0.0.0 Safari/537.36"

private data class Validated(
    val missingFields: List<String>,
    val detail: String,
)

private data class CaseResult(
    val name: String,
    val pageType: String,
    val ok: Boolean,
    val detail: String,
    val missingFields: List<String> = emptyList(),
    val skipped: Boolean = false,
)

private sealed interface Fetch {
    data class Ok(val status: Int, val html: String) : Fetch
    data class Error(val status: Int?, val detail: String) : Fetch
}

/**
 * Repeatable live-site parser inspection. Fetches real pages (optionally through a local proxy and
 * with a Cookie header file) and runs the production parsers on them, reporting the page type and
 * missing fields for every failed page.
 *
 * Run via `./gradlew :core:parser:liveSiteInspect` with optional `-PemakiInspectProxy=...`,
 * `-PemakiInspectCookieFile=...` (never committed) and `-PemakiInspectGid/Token=...` properties.
 */
fun main() {
    val baseUrl = property("emaki.inspect.baseUrl") ?: "https://e-hentai.org/"
    val proxy = property("emaki.inspect.proxy")
    val cookie = readCookie(property("emaki.inspect.cookieFile"), property("emaki.inspect.cookie"))
    val client = buildClient(proxy)
    val urls = GalleryUrlBuilder(baseUrl)
    val inspector = Inspector(client, cookie)

    println("== Emaki live-site parser inspection (${Instant.now()}) ==")
    println("base=$baseUrl proxy=${proxy ?: "system"} cookies=${if (cookie != null) "provided" else "none"}")

    var targetGid = property("emaki.inspect.gid")?.toLongOrNull()
    var targetToken = property("emaki.inspect.token")

    inspector.check(
        name = "gallery_feed",
        pageType = "gallery_list",
        url = urls.home(),
        parse = GalleryListParser::parse,
    ) { page ->
        val first = page.galleries.firstOrNull()
        val missing = buildList {
            if (page.galleries.isEmpty()) add("galleries")
            if (first != null) {
                if (first.gid <= 0) add("gid")
                if (first.token.isBlank()) add("token")
                if (first.title.isBlank()) add("title")
            }
        }
        if (first != null && missing.isEmpty()) {
            if (targetGid == null) targetGid = first.gid
            if (targetToken == null) targetToken = first.token
        }
        Validated(
            missing,
            "items=${page.galleries.size} next=${page.pagination.hasNext} count=${page.resultCount ?: "-"}",
        )
    }

    val gid = targetGid
    val token = targetToken
    if (gid == null || token == null) {
        inspector.skip("gallery_detail", "gallery", "skipped: no target gallery")
        inspector.skip("gallery_comments", "gallery_comments", "skipped: no target gallery")
        inspector.skip("archiver", "archive", "skipped: no target gallery")
    } else {
        inspector.check(
            name = "gallery_detail",
            pageType = "gallery",
            url = urls.galleryDetail(gid, token),
            parse = GalleryDetailParser::parse,
        ) { dto ->
            val missing = buildList {
                if (dto.gid <= 0) add("gid")
                if (dto.token.isBlank()) add("token")
                if (dto.title.isBlank()) add("title")
                if ((dto.pageCount ?: 0) <= 0) add("page_count")
            }
            Validated(
                missing,
                "gid=${dto.gid} pages=${dto.pageCount} tags=${dto.simpleTags.size} " +
                    "title=${dto.title.take(20)}",
            )
        }
        inspector.check(
            name = "gallery_comments",
            pageType = "gallery_comments",
            url = urls.galleryDetail(gid, token, allComments = true),
            emptyOk = true,
            parse = GalleryCommentsParser::parse,
        ) { page ->
            val first = page.comments.firstOrNull()
            val missing = buildList {
                if (first != null) {
                    // Comment id 0 is the uploader comment on the real site (`<a name="c0">`).
                    if (first.id < 0) add("comment_id")
                    if (first.user.isBlank()) add("comment_user")
                    if (first.postedAt.isBlank()) add("comment_posted_at")
                    if (first.contentText.isBlank()) add("comment_content")
                }
            }
            Validated(missing, "comments=${page.comments.size} hasMore=${page.hasMore}")
        }
        inspector.check(
            name = "archiver",
            pageType = "archive",
            url = urls.archive(gid, token),
            parse = ArchiveTorrentParser::parseArchive,
        ) { page ->
            val missing = buildList {
                if (page.directOptions.isEmpty() && page.hathOptions.isEmpty()) add("archive_options")
                if (page.gp == null && page.credits == null) add("gp_credits")
            }
            Validated(
                missing,
                "gp=${page.gp ?: "-"} credits=${page.credits ?: "-"} " +
                    "direct=${page.directOptions.size} hath=${page.hathOptions.size}",
            )
        }
        inspector.check(
            name = "torrents",
            pageType = "gallery_torrents",
            url = urls.torrents(gid, token),
            emptyOk = true,
            parse = ArchiveTorrentParser::parseTorrents,
        ) { page ->
            val first = page.torrents.firstOrNull()
            val missing = buildList {
                if (first != null) {
                    if (first.title.isBlank()) add("torrent_title")
                    if (first.torrentUrl.isBlank()) add("torrent_url")
                }
            }
            Validated(
                missing,
                "torrents=${page.torrents.size} magnets=${page.torrents.count { it.magnetUrl != null }}",
            )
        }
    }

    if (cookie == null) {
        inspector.skip("favorites", "favorites", "skipped: no cookie provided")
        inspector.skip("watched", "subscriptions", "skipped: no cookie provided")
    } else {
        inspector.check(
            name = "favorites",
            pageType = "favorites",
            url = urls.favorites(),
            parse = FavoritesParser::parse,
        ) { page ->
            val missing = buildList {
                if (page.folders.isEmpty()) add("folders")
                if (page.folders.any { it.name.isBlank() }) add("folder_name")
            }
            Validated(
                missing,
                "folders=${page.folders.size} selected=${page.selectedFolder} galleries=${page.galleries.size}",
            )
        }
        inspector.check(
            name = "watched",
            pageType = "subscriptions",
            url = urls.watched(),
            emptyOk = true,
            parse = SubscriptionsParser::parse,
        ) { page ->
            Validated(
                emptyList(),
                "watchedTags=${page.hasWatchedTags} galleries=${page.galleries.size} next=${page.pagination.hasNext}",
            )
        }
    }

    inspector.check(
        name = "toplist",
        pageType = "toplist_overview",
        url = urls.topLists(),
        parse = TopListParser::parse,
    ) { page ->
        val first = page.boards.firstOrNull()
        val missing = buildList {
            if (page.boards.isEmpty()) add("boards")
            if (first != null) {
                if (first.topListId <= 0) add("toplist_id")
                if (first.title.isBlank()) add("toplist_title")
            }
        }
        Validated(missing, "boards=${page.boards.size}")
    }

    var passed = 0
    var failed = 0
    var skipped = 0
    for (case in inspector.results) {
        val status = when {
            case.skipped -> {
                skipped += 1
                "SKIP"
            }
            case.ok -> {
                passed += 1
                "PASS"
            }
            else -> {
                failed += 1
                "FAIL"
            }
        }
        val suffix = if (case.ok) {
            case.detail
        } else {
            "missingFields=${case.missingFields} detail=${case.detail}"
        }
        println("[$status] ${case.name.padEnd(18)} pageType=${case.pageType.padEnd(20)} $suffix")
    }
    println("SUMMARY total=${inspector.results.size} passed=$passed failed=$failed skipped=$skipped")
    if (failed > 0) exitProcess(1)
}

private class Inspector(
    private val client: HttpClient,
    private val cookie: String?,
) {
    val results = mutableListOf<CaseResult>()

    fun <T> check(
        name: String,
        pageType: String,
        url: String,
        emptyOk: Boolean = false,
        parse: (String) -> ParseResult<T>,
        validate: (T) -> Validated,
    ) {
        when (val fetched = fetch(client, url, cookie)) {
            is Fetch.Error -> {
                val field = fetched.status?.let { "http_$it" } ?: "network_error"
                results += CaseResult(
                    name = name,
                    pageType = pageType,
                    ok = false,
                    detail = fetched.detail,
                    missingFields = listOf(field),
                )
            }
            is Fetch.Ok -> {
                val outcome = when (val parsed = parse(fetched.html)) {
                    is ParseResult.Success -> validate(parsed.value)
                    ParseResult.Empty -> if (emptyOk) {
                        Validated(emptyList(), "empty")
                    } else {
                        Validated(listOf(pageType), "empty")
                    }
                    is ParseResult.Restricted -> Validated(
                        listOf("restricted_${parsed.reason.name.lowercase()}"),
                        parsed.detail ?: "",
                    )
                    is ParseResult.Failure -> Validated(
                        parsed.missingFields.ifEmpty { listOf(pageType) },
                        parsed.detail ?: "",
                    )
                }
                results += CaseResult(
                    name = name,
                    pageType = pageType,
                    ok = outcome.missingFields.isEmpty(),
                    detail = outcome.detail,
                    missingFields = outcome.missingFields,
                )
            }
        }
    }

    fun skip(name: String, pageType: String, reason: String) {
        results += CaseResult(name, pageType, ok = true, detail = reason, skipped = true)
    }
}

private fun fetch(client: HttpClient, url: String, cookie: String?): Fetch {
    val builder = HttpRequest.newBuilder(URI.create(url))
        .timeout(Duration.ofSeconds(25))
        .header("User-Agent", USER_AGENT)
        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
        .GET()
    if (!cookie.isNullOrBlank()) builder.header("Cookie", cookie)
    return try {
        val response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() in 200..299) {
            Fetch.Ok(response.statusCode(), response.body())
        } else {
            Fetch.Error(response.statusCode(), "HTTP ${response.statusCode()}")
        }
    } catch (e: Exception) {
        Fetch.Error(null, "${e::class.simpleName}: ${e.message?.take(140)}")
    }
}

private fun buildClient(proxy: String?): HttpClient {
    val builder = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .followRedirects(HttpClient.Redirect.NORMAL)
    if (!proxy.isNullOrBlank()) {
        val uri = runCatching { URI(if (proxy.contains("://")) proxy else "http://$proxy") }.getOrNull()
        val host = uri?.host ?: "127.0.0.1"
        val port = uri?.port?.takeIf { it > 0 } ?: 7890
        builder.proxy(ProxySelector.of(InetSocketAddress(host, port)))
    }
    return builder.build()
}

private fun readCookie(filePath: String?, inline: String?): String? {
    val raw = when {
        !inline.isNullOrBlank() -> inline
        !filePath.isNullOrBlank() -> runCatching {
            val path = Path.of(filePath)
            if (Files.isRegularFile(path)) Files.readString(path) else null
        }.getOrNull()
        else -> null
    } ?: return null
    val normalized = raw.trim()
        .removePrefix("Cookie:")
        .removePrefix("cookie:")
        .replace("\r", "")
        .replace("\n", "; ")
    return normalized.trim().trim(';').takeIf { it.isNotBlank() }
}

private fun property(name: String): String? =
    System.getProperty(name)?.takeIf { it.isNotBlank() }
