package com.emaki.core.common.result

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppErrorTest {
    @Test
    fun retryableClassificationFollowsErrorKind() {
        assertTrue(AppError.Network(NetworkFailureKind.DNS).retryable)
        assertTrue(AppError.Network(NetworkFailureKind.CONNECT).retryable)
        assertTrue(AppError.Network(NetworkFailureKind.TLS).retryable)
        assertTrue(AppError.Network(NetworkFailureKind.IO).retryable)
        assertFalse(AppError.Network(NetworkFailureKind.INVALID_URL).retryable)

        assertTrue(AppError.Timeout.retryable)
        assertTrue(AppError.RateLimited(retryAfterSeconds = 5).retryable)

        assertTrue(AppError.Http(408).retryable)
        assertTrue(AppError.Http(500).retryable)
        assertTrue(AppError.Http(503).retryable)
        assertFalse(AppError.Http(400).retryable)
        assertFalse(AppError.Http(401).retryable)
        assertFalse(AppError.Http(404).retryable)

        assertFalse(AppError.AuthRequired("login").retryable)
        assertFalse(AppError.SiteChallenge("captcha").retryable)
        assertFalse(AppError.Parse(pageType = "gallery", missingFields = listOf("title")).retryable)
        assertFalse(AppError.Decode("corrupt").retryable)
        assertFalse(AppError.Storage("disk full").retryable)
        assertTrue(AppError.Offline.retryable)
        assertFalse(AppError.Cancelled.retryable)
    }

    @Test
    fun eachErrorKindHasStableMessageKey() {
        val keys = listOf(
            AppError.Network() to "error_network",
            AppError.Timeout to "error_timeout",
            AppError.Http(404) to "error_http",
            AppError.RateLimited() to "error_rate_limited",
            AppError.AuthRequired() to "error_auth_required",
            AppError.SiteChallenge() to "error_site_challenge",
            AppError.Parse() to "error_parse",
            AppError.Decode() to "error_decode",
            AppError.Storage() to "error_storage",
            AppError.Offline to "error_offline",
            AppError.Cancelled to "error_cancelled",
        )
        for ((error, expectedKey) in keys) {
            assertEquals(expectedKey, error.messageKey)
        }
        assertEquals(11, keys.map { it.second }.toSet().size)
    }
}
