package com.emaki.core.network

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.result.NetworkFailureKind
import com.emaki.core.common.time.Clock
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.random.Random

class HttpClient internal constructor(
    private val okHttpClient: OkHttpClient,
    private val clientName: String,
    private val retryPolicy: RetryPolicy,
    private val rateLimiter: HostRateLimiter,
    private val diagnostics: RequestDiagnostics,
    private val clock: Clock,
    private val random: Random,
    private val delayBeforeRetry: suspend (Long) -> Unit,
) {
    /**
     * Executes [request] without blocking the calling thread (OkHttp async enqueue).
     * Coroutine cancellation cancels the underlying OkHttp call and propagates as
     * [kotlinx.coroutines.CancellationException]. Idempotent GET requests are retried per [RetryPolicy].
     * Attempts are gated by the per-host [rateLimiter]; failures back off the host for later requests.
     */
    suspend fun execute(request: HttpRequest): AppResult<RawResponse> {
        currentCoroutineContext().ensureActive()
        val host = request.url.toHttpUrlOrNull()?.host.orEmpty()
        val maxAttempts = retryPolicy.maxAttemptsFor(request)
        var attempt = 1
        while (true) {
            val outcome = rateLimiter.withPermit(host) { executeOnce(request) }
            recordDiagnostic(request, outcome, attempt, maxAttempts)
            val result = outcome.result
            if (result is AppResult.Success) {
                rateLimiter.recordSuccess(host)
                return result
            }
            val error = (result as AppResult.Failure).error
            if (attempt >= maxAttempts || !error.retryable) {
                if (error.retryable) {
                    rateLimiter.recordFailure(
                        host,
                        retryAfterSeconds = (error as? AppError.RateLimited)?.retryAfterSeconds,
                    )
                }
                return result
            }
            currentCoroutineContext().ensureActive()
            delayBeforeRetry(retryPolicy.delayMillis(attempt, error, random))
            attempt++
        }
    }

    /**
     * Streams a GET (or other) response body into [target] without buffering it in memory.
     * Writes a sibling `.tmp` file first and atomically renames it on success; on failure or
     * coroutine cancellation the temporary file is removed. Progress is reported as bytes written.
     */
    suspend fun downloadToFile(
        request: HttpRequest,
        target: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit = { _, _ -> },
    ): AppResult<DownloadedFile> {
        currentCoroutineContext().ensureActive()
        val okRequest = request.toOkHttpRequest()
            ?: return AppResult.Failure(AppError.Network(NetworkFailureKind.INVALID_URL))
        val host = request.url.toHttpUrlOrNull()?.host.orEmpty()
        val result = rateLimiter.withPermit(host) {
            currentCoroutineContext().ensureActive()
            suspendCancellableCoroutine<AppResult<DownloadedFile>> { continuation ->
                val call = okHttpClient.newCall(okRequest)
                continuation.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (!continuation.isActive) return
                        val error = NetworkErrorMapper.mapIOException(e, callCanceled = call.isCanceled())
                        continuation.resume(AppResult.Failure(error))
                    }

                    override fun onResponse(call: Call, response: Response) {
                        val outcome = try {
                            response.use { raw ->
                                if (!raw.isSuccessful) {
                                    AppResult.Failure(
                                        NetworkErrorMapper.mapHttp(raw.code, raw.header("Retry-After")),
                                    )
                                } else {
                                    writeDownloadBody(raw, target, onProgress, continuation)
                                }
                            }
                        } catch (e: IOException) {
                            AppResult.Failure(
                                NetworkErrorMapper.mapIOException(e, callCanceled = call.isCanceled()),
                            )
                        } catch (e: SecurityException) {
                            AppResult.Failure(AppError.Storage(e.message ?: "download_failed"))
                        }
                        if (continuation.isActive) continuation.resume(outcome)
                    }
                })
            }
        }
        when (result) {
            is AppResult.Success -> rateLimiter.recordSuccess(host)
            is AppResult.Failure -> if (result.error.retryable) {
                rateLimiter.recordFailure(
                    host,
                    retryAfterSeconds = (result.error as? AppError.RateLimited)?.retryAfterSeconds,
                )
            }
        }
        return result
    }

    private suspend fun executeOnce(request: HttpRequest): AttemptOutcome {
        val okHttpRequest = request.toOkHttpRequest()
            ?: return AttemptOutcome(AppResult.Failure(AppError.Network(NetworkFailureKind.INVALID_URL)), 0L)
        val startNanos = System.nanoTime()
        return suspendCancellableCoroutine { continuation ->
            val call = okHttpClient.newCall(okHttpRequest)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!continuation.isActive) return
                    val error = NetworkErrorMapper.mapIOException(e, callCanceled = call.isCanceled())
                    continuation.resume(AttemptOutcome(AppResult.Failure(error), elapsedMillis(startNanos)))
                }

                override fun onResponse(call: Call, response: Response) {
                    val outcome = try {
                        response.use { raw ->
                            val elapsed = elapsedMillis(startNanos)
                            if (raw.isSuccessful) {
                                AttemptOutcome(AppResult.Success(raw.toRawResponse(elapsed)), elapsed)
                            } else {
                                val error = NetworkErrorMapper.mapHttp(raw.code, raw.header("Retry-After"))
                                AttemptOutcome(AppResult.Failure(error), elapsed)
                            }
                        }
                    } catch (e: IOException) {
                        val error = NetworkErrorMapper.mapIOException(e, callCanceled = call.isCanceled())
                        AttemptOutcome(AppResult.Failure(error), elapsedMillis(startNanos))
                    }
                    if (continuation.isActive) continuation.resume(outcome)
                }
            })
        }
    }

    private fun recordDiagnostic(
        request: HttpRequest,
        outcome: AttemptOutcome,
        attempt: Int,
        maxAttempts: Int,
    ) {
        val result = outcome.result
        val error = (result as? AppResult.Failure)?.error
        val statusCode = when (result) {
            is AppResult.Success -> result.value.statusCode
            is AppResult.Failure -> when (val failure = result.error) {
                is AppError.Http -> failure.code
                is AppError.RateLimited -> NetworkErrorMapper.HTTP_TOO_MANY_REQUESTS
                else -> null
            }
        }
        diagnostics.record(
            RequestDiagnostic(
                timestampMillis = clock.nowEpochMillis(),
                client = clientName,
                method = request.method.name,
                host = request.url.toHttpUrlOrNull()?.host.orEmpty(),
                statusCode = statusCode,
                errorType = error?.let { it::class.simpleName },
                durationMillis = outcome.durationMillis,
                attempt = attempt,
                maxAttempts = maxAttempts,
            ),
        )
    }

    private data class AttemptOutcome(
        val result: AppResult<RawResponse>,
        val durationMillis: Long,
    )
}

private fun writeDownloadBody(
    response: Response,
    target: File,
    onProgress: (Long, Long?) -> Unit,
    continuation: CancellableContinuation<AppResult<DownloadedFile>>,
): AppResult<DownloadedFile> {
    val parent = target.parentFile
    if (parent != null && !parent.exists()) parent.mkdirs()
    val temp = File(parent, "${target.name}.tmp")
    temp.delete()
    val body = response.body ?: return AppResult.Failure(AppError.Network(NetworkFailureKind.IO))
    val total = body.contentLength().takeIf { it >= 0 }
    var written = 0L
    try {
        body.byteStream().use { source ->
            FileOutputStream(temp).use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    if (!continuation.isActive) throw IOException("download_cancelled")
                    val read = source.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    output.write(buffer, 0, read)
                    written += read
                    onProgress(written, total)
                }
                output.flush()
            }
        }
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        return AppResult.Success(
            DownloadedFile(
                path = target.absolutePath,
                sizeBytes = written,
                statusCode = response.code,
                contentType = response.header("Content-Type"),
                finalUrl = response.request.url.toString(),
            ),
        )
    } catch (e: IOException) {
        temp.delete()
        throw e
    } catch (e: SecurityException) {
        temp.delete()
        throw e
    }
}

private fun Response.toRawResponse(durationMillis: Long): RawResponse {
    val responseBody = body
    val charset = responseBody.contentType()?.charset() ?: Charsets.UTF_8
    val bytes = responseBody.bytes()
    val headerMap = LinkedHashMap<String, MutableList<String>>()
    for (index in 0 until headers.size) {
        headerMap.getOrPut(headers.name(index).lowercase(Locale.ROOT)) { mutableListOf() }
            .add(headers.value(index))
    }
    return RawResponse(
        url = request.url.toString(),
        statusCode = code,
        headers = headerMap.mapValues { (_, values) -> values.toList() },
        body = bytes,
        charset = charset,
        durationMillis = durationMillis,
    )
}

private fun elapsedMillis(startNanos: Long): Long =
    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos).coerceAtLeast(0L)
