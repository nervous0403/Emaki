package com.emaki.core.network

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.NetworkFailureKind
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

internal object NetworkErrorMapper {
    const val HTTP_TOO_MANY_REQUESTS = 429
    private const val CANCELED_MESSAGE = "Canceled"
    private const val CANCELED_DUE_TO_PREFIX = "canceled due to"
    private const val MAX_RETRY_AFTER_SECONDS = Long.MAX_VALUE / 1_000

    fun mapHttp(statusCode: Int, retryAfterHeader: String?): AppError =
        if (statusCode == HTTP_TOO_MANY_REQUESTS) {
            AppError.RateLimited(retryAfterSeconds = parseRetryAfterSeconds(retryAfterHeader))
        } else {
            AppError.Http(statusCode)
        }

    fun mapIOException(error: IOException, callCanceled: Boolean): AppError {
        if (callCanceled) {
            // While our await is still active, the only in-flight cancel source is OkHttp's own
            // call timeout (coroutine cancellation cancels the continuation first), so it maps to
            // Timeout. OkHttp's "canceled due to <throwable>" path signals an unexpected failure.
            return if (error.message?.startsWith(CANCELED_DUE_TO_PREFIX) == true) {
                AppError.Network(NetworkFailureKind.IO)
            } else {
                AppError.Timeout
            }
        }
        return when (error) {
            is SocketTimeoutException -> AppError.Timeout
            is InterruptedIOException -> AppError.Timeout
            is UnknownHostException -> AppError.Network(NetworkFailureKind.DNS)
            is SSLException -> AppError.Network(NetworkFailureKind.TLS)
            is ConnectException -> AppError.Network(NetworkFailureKind.CONNECT)
            is ProtocolException -> AppError.Network(NetworkFailureKind.PROTOCOL)
            else -> if (error.message == CANCELED_MESSAGE) {
                AppError.Cancelled
            } else {
                AppError.Network(NetworkFailureKind.IO)
            }
        }
    }

    fun parseRetryAfterSeconds(value: String?): Long? =
        value?.trim()?.toLongOrNull()?.takeIf { it in 0..MAX_RETRY_AFTER_SECONDS }
}
