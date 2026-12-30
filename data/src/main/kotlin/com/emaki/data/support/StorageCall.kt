package com.emaki.data.support

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal suspend fun <T> storageCall(block: suspend () -> T): AppResult<T> =
    try {
        AppResult.Success(block())
    } catch (e: CancellationException) {
        // Room cancels its own scope (throwing JobCancellationException) when the database is
        // closed; map that to Storage only while the caller's coroutine is still active.
        currentCoroutineContext().ensureActive()
        AppResult.Failure(AppError.Storage(detail = e::class.simpleName))
    } catch (e: Exception) {
        AppResult.Failure(AppError.Storage(detail = e::class.simpleName))
    }

/** Cache writes must never turn a successful network read into a failure. */
internal suspend fun tryCacheWrite(block: suspend () -> Unit) {
    try {
        block()
    } catch (e: CancellationException) {
        currentCoroutineContext().ensureActive()
    } catch (_: Exception) {
        // Best-effort cache maintenance only.
    }
}
