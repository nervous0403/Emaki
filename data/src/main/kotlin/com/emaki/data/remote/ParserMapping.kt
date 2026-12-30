package com.emaki.data.remote

import com.emaki.core.common.result.AppError
import com.emaki.core.parser.ParseResult
import com.emaki.core.parser.RestrictionReason
import com.emaki.domain.diagnostics.ParseFailureRecorder

internal fun RestrictionReason.toAppError(): AppError = when (this) {
    RestrictionReason.LOGIN_REQUIRED -> AppError.AuthRequired(reason = name)
    RestrictionReason.CAPTCHA -> AppError.SiteChallenge(reason = name)
    RestrictionReason.CONTENT_RESTRICTED -> AppError.SiteChallenge(reason = name)
    RestrictionReason.GALLERY_UNAVAILABLE -> {
        ParseFailureRecorder.record(pageType = "gallery", missingFields = listOf("gallery_unavailable"))
        AppError.Parse(
            pageType = "gallery",
            missingFields = listOf("gallery_unavailable"),
        )
    }
}

internal fun ParseResult.Restricted.toAppError(): AppError = reason.toAppError()

internal fun ParseResult.Failure.toAppError(): AppError {
    ParseFailureRecorder.record(pageType = pageType, missingFields = missingFields)
    return AppError.Parse(pageType = pageType, missingFields = missingFields)
}
