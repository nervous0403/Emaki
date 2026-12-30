package com.emaki.core.network

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.NetworkFailureKind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class NetworkErrorMapperTest {
    @Test
    fun mapsRateLimitedStatusWithRetryAfterSeconds() {
        assertEquals(AppError.RateLimited(retryAfterSeconds = 2L), NetworkErrorMapper.mapHttp(429, " 2 "))
        assertEquals(AppError.RateLimited(retryAfterSeconds = null), NetworkErrorMapper.mapHttp(429, null))
        assertEquals(AppError.RateLimited(retryAfterSeconds = null), NetworkErrorMapper.mapHttp(429, ""))
        assertEquals(AppError.RateLimited(retryAfterSeconds = null), NetworkErrorMapper.mapHttp(429, "-1"))
        assertEquals(AppError.RateLimited(retryAfterSeconds = null), NetworkErrorMapper.mapHttp(429, "Wed, 21 Oct 2015 07:28:00 GMT"))
    }

    @Test
    fun mapsOtherHttpStatusToHttpError() {
        assertEquals(AppError.Http(500), NetworkErrorMapper.mapHttp(500, null))
        assertEquals(AppError.Http(404), NetworkErrorMapper.mapHttp(404, "2"))
        assertEquals(AppError.Http(403), NetworkErrorMapper.mapHttp(403, null))
    }

    @Test
    fun mapsTimeoutExceptions() {
        assertEquals(AppError.Timeout, NetworkErrorMapper.mapIOException(SocketTimeoutException("timeout"), callCanceled = false))
        assertEquals(AppError.Timeout, NetworkErrorMapper.mapIOException(InterruptedIOException("timeout"), callCanceled = false))
    }

    @Test
    fun mapsNetworkFailureKinds() {
        assertEquals(
            AppError.Network(NetworkFailureKind.DNS),
            NetworkErrorMapper.mapIOException(UnknownHostException("e-hentai.org"), callCanceled = false),
        )
        assertEquals(
            AppError.Network(NetworkFailureKind.TLS),
            NetworkErrorMapper.mapIOException(SSLHandshakeException("handshake failed"), callCanceled = false),
        )
        assertEquals(
            AppError.Network(NetworkFailureKind.CONNECT),
            NetworkErrorMapper.mapIOException(ConnectException("refused"), callCanceled = false),
        )
        assertEquals(
            AppError.Network(NetworkFailureKind.PROTOCOL),
            NetworkErrorMapper.mapIOException(ProtocolException("unexpected status line"), callCanceled = false),
        )
        assertEquals(
            AppError.Network(NetworkFailureKind.IO),
            NetworkErrorMapper.mapIOException(IOException("unexpected end of stream"), callCanceled = false),
        )
    }

    @Test
    fun mapsCanceledCall() {
        assertEquals(AppError.Cancelled, NetworkErrorMapper.mapIOException(IOException("Canceled"), callCanceled = false))
        assertEquals(AppError.Timeout, NetworkErrorMapper.mapIOException(IOException("Canceled"), callCanceled = true))
        assertEquals(
            AppError.Network(NetworkFailureKind.IO),
            NetworkErrorMapper.mapIOException(IOException("canceled due to boom"), callCanceled = true),
        )
    }
}
