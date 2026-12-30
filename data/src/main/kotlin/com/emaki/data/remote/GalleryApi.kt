package com.emaki.data.remote

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.parser.GalleryDetailParser
import com.emaki.core.parser.ParseResult

internal data class ApiCredentials(
    val uid: Long,
    val key: String,
)

/** Fetches live gallery detail HTML to obtain the per-gallery API uid/key pair. */
internal suspend fun SiteContentSource.loadApiCredentials(
    gid: Long,
    token: String,
    pageType: String,
): AppResult<ApiCredentials> {
    val cleanToken = token.trim()
    if (gid <= 0 || cleanToken.isEmpty()) {
        return AppResult.Failure(AppError.Parse(pageType, listOf("token")))
    }
    val html = when (val content = getText(urlBuilder.galleryDetail(gid, cleanToken))) {
        is AppResult.Failure -> return content
        is AppResult.Success -> content.value
    }
    val detail = when (val parsed = GalleryDetailParser.parse(html)) {
        is ParseResult.Success -> parsed.value
        ParseResult.Empty -> return AppResult.Failure(AppError.Parse(pageType, listOf("credentials")))
        is ParseResult.Restricted -> return AppResult.Failure(parsed.toAppError())
        is ParseResult.Failure -> return AppResult.Failure(parsed.toAppError())
    }
    val uid = detail.apiUid
        ?: return AppResult.Failure(AppError.Parse(pageType, listOf("apiuid")))
    val key = detail.apiKey?.takeIf { it.isNotBlank() }
        ?: return AppResult.Failure(AppError.Parse(pageType, listOf("apikey")))
    return AppResult.Success(ApiCredentials(uid = uid, key = key))
}
