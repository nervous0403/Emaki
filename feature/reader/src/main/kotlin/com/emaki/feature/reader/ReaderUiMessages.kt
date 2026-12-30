package com.emaki.feature.reader

import androidx.annotation.StringRes
import com.emaki.core.common.result.AppError

@StringRes
internal fun AppError.readerMessageRes(): Int = when (this) {
    is AppError.Network -> R.string.reader_error_network
    AppError.Timeout -> R.string.reader_error_timeout
    is AppError.Http -> R.string.reader_error_http
    is AppError.RateLimited -> R.string.reader_error_rate_limited
    is AppError.AuthRequired -> R.string.reader_error_auth_required
    is AppError.SiteChallenge -> R.string.reader_error_site_challenge
    is AppError.Parse -> R.string.reader_error_parse
    is AppError.Decode -> R.string.reader_error_decode
    is AppError.Storage -> R.string.reader_error_storage
    AppError.Offline -> R.string.reader_error_offline
    AppError.Cancelled -> R.string.reader_error_cancelled
}
