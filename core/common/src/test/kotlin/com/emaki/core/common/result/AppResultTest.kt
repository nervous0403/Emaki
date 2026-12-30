package com.emaki.core.common.result

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppResultTest {
    @Test
    fun successExposesValueAndFlags() {
        val result: AppResult<Int> = AppResult.success(42)
        assertTrue(result.isSuccess)
        assertFalse(result.isFailure)
        assertEquals(42, result.getOrNull())
        assertNull(result.errorOrNull())
    }

    @Test
    fun failureExposesErrorAndFlags() {
        val error = AppError.Http(503)
        val result: AppResult<Int> = AppResult.failure(error)
        assertTrue(result.isFailure)
        assertFalse(result.isSuccess)
        assertNull(result.getOrNull())
        assertEquals(error, result.errorOrNull())
    }

    @Test
    fun mapTransformsSuccessValue() {
        val result: AppResult<Int> = AppResult.success(21)
        assertEquals(AppResult.Success("value=42"), result.map { "value=${it * 2}" })
    }

    @Test
    fun mapKeepsFailureUnchanged() {
        val result: AppResult<Int> = AppResult.failure(AppError.Timeout)
        assertEquals(result, result.map { it * 2 })
    }

    @Test
    fun foldInvokesMatchingBranch() {
        val success: AppResult<Int> = AppResult.success(1)
        val failure: AppResult<Int> = AppResult.failure(AppError.Cancelled)
        assertEquals("ok:1", success.fold(onSuccess = { "ok:$it" }, onFailure = { "err:${it.messageKey}" }))
        assertEquals("err:error_cancelled", failure.fold(onSuccess = { "ok:$it" }, onFailure = { "err:${it.messageKey}" }))
    }
}
