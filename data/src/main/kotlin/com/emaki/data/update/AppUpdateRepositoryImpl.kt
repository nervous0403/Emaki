package com.emaki.data.update

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.network.HttpClient
import com.emaki.core.network.HttpRequest
import com.emaki.domain.update.AppReleaseInfo
import com.emaki.domain.update.AppUpdateRepository
import com.emaki.domain.update.AppVersionRules
import com.emaki.domain.update.EmakiProject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Reads GitHub's `releases/latest` JSON into a domain release model. */
internal object GitHubReleaseParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(payload: String): AppReleaseInfo? {
        val root = try {
            json.parseToJsonElement(payload)
        } catch (_: Exception) {
            return null
        } as? JsonObject ?: return null
        val tag = root.string("tag_name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val assets = root["assets"] as? JsonArray
        val apkUrl = assets
            ?.mapNotNull { (it as? JsonObject)?.string("browser_download_url") }
            ?.firstOrNull { it.endsWith(".apk", ignoreCase = true) }
        val releaseUrl = root.string("html_url")?.trim()?.takeIf { it.isNotEmpty() }
            ?: EmakiProject.RELEASES_URL
        return AppReleaseInfo(
            version = AppVersionRules.normalize(tag) ?: tag.removePrefix("v"),
            tagName = tag,
            name = root.string("name")?.trim()?.takeIf { it.isNotEmpty() },
            notes = root.string("body")?.trim()?.takeIf { it.isNotEmpty() },
            releaseUrl = releaseUrl,
            downloadUrl = apkUrl ?: releaseUrl,
            publishedAt = root.string("published_at")?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
}

class AppUpdateRepositoryImpl(
    private val clientProvider: () -> HttpClient,
    private val apiUrl: String = EmakiProject.LATEST_RELEASE_API_URL,
) : AppUpdateRepository {
    override suspend fun checkLatestRelease(): AppResult<AppReleaseInfo> {
        val request = HttpRequest.get(
            url = apiUrl,
            headers = mapOf(
                "Accept" to "application/vnd.github+json",
                "User-Agent" to "Emaki-Android",
            ),
        )
        val response = when (val result = clientProvider().execute(request)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        val parsed = GitHubReleaseParser.parse(response.text())
            ?: return AppResult.Failure(
                AppError.Parse(
                    pageType = "update",
                    missingFields = listOf("tag_name"),
                    detail = "release_json",
                ),
            )
        return AppResult.Success(parsed)
    }
}
