package com.emaki.domain.download

enum class DownloadRejectionReason {
    ILLEGAL_TRANSITION,
    RETRY_LIMIT_REACHED,
}

enum class DownloadCleanupScope {
    CANCEL,
    DELETE,
}

data class DownloadTaskMachineState(
    val status: DownloadTaskStatus,
    val retryCount: Int = 0,
)

sealed interface DownloadTaskEvent {
    data object Start : DownloadTaskEvent

    data object Resolved : DownloadTaskEvent

    data object Pause : DownloadTaskEvent

    data object Resume : DownloadTaskEvent

    data object Complete : DownloadTaskEvent

    data class Fail(val reason: String) : DownloadTaskEvent

    data object Cancel : DownloadTaskEvent

    data object Retry : DownloadTaskEvent

    data object AutoRetry : DownloadTaskEvent

    data object ReconcileInterrupted : DownloadTaskEvent

    data class ReconcileMissingFiles(val reason: String = DownloadErrors.MISSING_FILES) : DownloadTaskEvent

    data object ReconcileComplete : DownloadTaskEvent
}

sealed interface DownloadTaskEffect {
    data class SetErrorMessage(val message: String?) : DownloadTaskEffect

    data object SetCompletedAt : DownloadTaskEffect

    data object ClearCompletedAt : DownloadTaskEffect

    data object ResetInFlightPages : DownloadTaskEffect

    data class ResetFailedPages(val resetAttempts: Boolean) : DownloadTaskEffect

    data object ResetPendingAttempts : DownloadTaskEffect

    data object ResetAllPages : DownloadTaskEffect

    data class CleanupFiles(val scope: DownloadCleanupScope) : DownloadTaskEffect
}

data class DownloadTaskRejection(
    val from: DownloadTaskStatus,
    val event: DownloadTaskEvent,
    val reason: DownloadRejectionReason,
    val detail: String,
)

sealed interface DownloadTaskTransition {
    data class Accepted(
        val from: DownloadTaskMachineState,
        val to: DownloadTaskMachineState,
        val effects: List<DownloadTaskEffect>,
    ) : DownloadTaskTransition

    data class Rejected(val rejection: DownloadTaskRejection) : DownloadTaskTransition
}

/**
 * Pure task lifecycle machine. Only the first-release transitions are modelled; every other
 * (state, event) pair is rejected so callers can record it without mutating persisted state.
 */
object DownloadTaskStateMachine {
    private val cancelableStates = setOf(
        DownloadTaskStatus.QUEUED,
        DownloadTaskStatus.RESOLVING,
        DownloadTaskStatus.DOWNLOADING,
        DownloadTaskStatus.PAUSED,
        DownloadTaskStatus.FAILED,
    )

    private val reconcilableCompleteStates = setOf(
        DownloadTaskStatus.QUEUED,
        DownloadTaskStatus.RESOLVING,
        DownloadTaskStatus.DOWNLOADING,
        DownloadTaskStatus.PAUSED,
        DownloadTaskStatus.FAILED,
    )

    fun transition(
        state: DownloadTaskMachineState,
        event: DownloadTaskEvent,
        maxAutoRetries: Int = DownloadRetryPolicy.MAX_AUTO_RETRIES,
    ): DownloadTaskTransition {
        val from = state.status
        val rejection = DownloadTaskRejection(
            from = from,
            event = event,
            reason = DownloadRejectionReason.ILLEGAL_TRANSITION,
            detail = "$from cannot handle ${event.label()}",
        )

        fun accept(
            toStatus: DownloadTaskStatus,
            effects: List<DownloadTaskEffect>,
            retryCount: Int = state.retryCount,
        ): DownloadTaskTransition = DownloadTaskTransition.Accepted(
            from = state,
            to = DownloadTaskMachineState(status = toStatus, retryCount = retryCount),
            effects = effects,
        )

        return when (event) {
            DownloadTaskEvent.Start -> when (from) {
                DownloadTaskStatus.QUEUED -> accept(
                    DownloadTaskStatus.RESOLVING,
                    listOf(DownloadTaskEffect.SetErrorMessage(null)),
                )
                else -> DownloadTaskTransition.Rejected(rejection)
            }
            DownloadTaskEvent.Resolved -> when (from) {
                DownloadTaskStatus.RESOLVING -> accept(
                    DownloadTaskStatus.DOWNLOADING,
                    listOf(DownloadTaskEffect.SetErrorMessage(null)),
                )
                else -> DownloadTaskTransition.Rejected(rejection)
            }
            DownloadTaskEvent.Pause -> when (from) {
                DownloadTaskStatus.DOWNLOADING -> accept(
                    DownloadTaskStatus.PAUSED,
                    listOf(DownloadTaskEffect.ResetInFlightPages),
                )
                else -> DownloadTaskTransition.Rejected(rejection)
            }
            DownloadTaskEvent.Resume -> when (from) {
                DownloadTaskStatus.PAUSED -> accept(DownloadTaskStatus.DOWNLOADING, emptyList())
                else -> DownloadTaskTransition.Rejected(rejection)
            }
            DownloadTaskEvent.Complete -> when (from) {
                DownloadTaskStatus.DOWNLOADING -> accept(
                    DownloadTaskStatus.COMPLETED,
                    listOf(
                        DownloadTaskEffect.SetErrorMessage(null),
                        DownloadTaskEffect.SetCompletedAt,
                    ),
                )
                else -> DownloadTaskTransition.Rejected(rejection)
            }
            is DownloadTaskEvent.Fail -> when (from) {
                DownloadTaskStatus.RESOLVING,
                DownloadTaskStatus.DOWNLOADING,
                -> accept(
                    DownloadTaskStatus.FAILED,
                    listOf(
                        DownloadTaskEffect.SetErrorMessage(event.reason),
                        DownloadTaskEffect.ResetInFlightPages,
                    ),
                )
                else -> DownloadTaskTransition.Rejected(rejection)
            }
            DownloadTaskEvent.Cancel -> when (from) {
                in cancelableStates -> accept(
                    DownloadTaskStatus.CANCELED,
                    listOf(
                        DownloadTaskEffect.SetErrorMessage(null),
                        DownloadTaskEffect.ClearCompletedAt,
                        DownloadTaskEffect.ResetInFlightPages,
                        DownloadTaskEffect.ResetAllPages,
                        DownloadTaskEffect.CleanupFiles(DownloadCleanupScope.CANCEL),
                    ),
                )
                else -> DownloadTaskTransition.Rejected(rejection)
            }
            DownloadTaskEvent.Retry -> when (from) {
                DownloadTaskStatus.FAILED -> accept(
                    DownloadTaskStatus.QUEUED,
                    listOf(
                        DownloadTaskEffect.SetErrorMessage(null),
                        DownloadTaskEffect.ClearCompletedAt,
                        DownloadTaskEffect.ResetFailedPages(resetAttempts = true),
                        DownloadTaskEffect.ResetPendingAttempts,
                    ),
                    retryCount = 0,
                )
                else -> DownloadTaskTransition.Rejected(rejection)
            }
            DownloadTaskEvent.AutoRetry -> when (from) {
                DownloadTaskStatus.FAILED -> {
                    if (state.retryCount >= maxAutoRetries) {
                        DownloadTaskTransition.Rejected(
                            rejection.copy(
                                reason = DownloadRejectionReason.RETRY_LIMIT_REACHED,
                                detail = "auto retry limit $maxAutoRetries reached (${state.retryCount})",
                            ),
                        )
                    } else {
                        accept(
                            DownloadTaskStatus.QUEUED,
                            listOf(
                                DownloadTaskEffect.SetErrorMessage(null),
                                DownloadTaskEffect.ClearCompletedAt,
                                DownloadTaskEffect.ResetFailedPages(resetAttempts = false),
                            ),
                            retryCount = state.retryCount + 1,
                        )
                    }
                }
                else -> DownloadTaskTransition.Rejected(rejection)
            }
            DownloadTaskEvent.ReconcileInterrupted -> when (from) {
                DownloadTaskStatus.RESOLVING,
                DownloadTaskStatus.DOWNLOADING,
                -> accept(
                    DownloadTaskStatus.QUEUED,
                    listOf(
                        DownloadTaskEffect.SetErrorMessage(null),
                        DownloadTaskEffect.ResetInFlightPages,
                    ),
                )
                else -> DownloadTaskTransition.Rejected(rejection)
            }
            is DownloadTaskEvent.ReconcileMissingFiles -> when (from) {
                DownloadTaskStatus.COMPLETED -> accept(
                    DownloadTaskStatus.FAILED,
                    listOf(
                        DownloadTaskEffect.SetErrorMessage(event.reason),
                        DownloadTaskEffect.ClearCompletedAt,
                        DownloadTaskEffect.ResetFailedPages(resetAttempts = true),
                        DownloadTaskEffect.ResetPendingAttempts,
                    ),
                    retryCount = 0,
                )
                else -> DownloadTaskTransition.Rejected(rejection)
            }
            DownloadTaskEvent.ReconcileComplete -> when (from) {
                in reconcilableCompleteStates -> accept(
                    DownloadTaskStatus.COMPLETED,
                    listOf(
                        DownloadTaskEffect.SetErrorMessage(null),
                        DownloadTaskEffect.SetCompletedAt,
                    ),
                    retryCount = 0,
                )
                else -> DownloadTaskTransition.Rejected(rejection)
            }
        }
    }
}

data class DownloadPageMachineState(
    val status: DownloadPageStatus,
    val attemptCount: Int = 0,
)

sealed interface DownloadPageEvent {
    data object Start : DownloadPageEvent

    data class Complete(val filePath: String, val sizeBytes: Long?) : DownloadPageEvent

    data class Fail(val reason: String) : DownloadPageEvent

    data object Retry : DownloadPageEvent

    data object Reset : DownloadPageEvent

    data class ReconcileDone(val filePath: String, val sizeBytes: Long?) : DownloadPageEvent
}

sealed interface DownloadPageEffect {
    data class SetErrorMessage(val message: String?) : DownloadPageEffect

    data class AttachFile(val filePath: String, val sizeBytes: Long?) : DownloadPageEffect

    data object ClearFile : DownloadPageEffect
}

data class DownloadPageRejection(
    val from: DownloadPageStatus,
    val event: DownloadPageEvent,
    val reason: DownloadRejectionReason,
    val detail: String,
)

sealed interface DownloadPageTransition {
    data class Accepted(
        val from: DownloadPageMachineState,
        val to: DownloadPageMachineState,
        val effects: List<DownloadPageEffect>,
    ) : DownloadPageTransition

    data class Rejected(val rejection: DownloadPageRejection) : DownloadPageTransition
}

/**
 * Pure page lifecycle machine. Attempts are consumed on [DownloadPageEvent.Start]; exhausted
 * attempts reject further starts until a manual/reconcile [DownloadPageEvent.Reset] clears them.
 */
object DownloadPageStateMachine {
    fun transition(
        state: DownloadPageMachineState,
        event: DownloadPageEvent,
        maxAttempts: Int = DownloadRetryPolicy.MAX_PAGE_ATTEMPTS,
    ): DownloadPageTransition {
        val from = state.status
        val rejection = DownloadPageRejection(
            from = from,
            event = event,
            reason = DownloadRejectionReason.ILLEGAL_TRANSITION,
            detail = "$from cannot handle ${event.label()}",
        )

        fun accept(
            toStatus: DownloadPageStatus,
            effects: List<DownloadPageEffect>,
            attemptCount: Int = state.attemptCount,
        ): DownloadPageTransition = DownloadPageTransition.Accepted(
            from = state,
            to = DownloadPageMachineState(status = toStatus, attemptCount = attemptCount),
            effects = effects,
        )

        return when (event) {
            DownloadPageEvent.Start -> when (from) {
                DownloadPageStatus.PENDING -> {
                    if (state.attemptCount >= maxAttempts) {
                        DownloadPageTransition.Rejected(
                            rejection.copy(
                                reason = DownloadRejectionReason.RETRY_LIMIT_REACHED,
                                detail = "page attempt limit $maxAttempts reached (${state.attemptCount})",
                            ),
                        )
                    } else {
                        accept(
                            DownloadPageStatus.DOWNLOADING,
                            listOf(DownloadPageEffect.SetErrorMessage(null)),
                            attemptCount = state.attemptCount + 1,
                        )
                    }
                }
                else -> DownloadPageTransition.Rejected(rejection)
            }
            is DownloadPageEvent.Complete -> when (from) {
                DownloadPageStatus.DOWNLOADING -> accept(
                    DownloadPageStatus.DONE,
                    listOf(
                        DownloadPageEffect.SetErrorMessage(null),
                        DownloadPageEffect.AttachFile(event.filePath, event.sizeBytes),
                    ),
                )
                else -> DownloadPageTransition.Rejected(rejection)
            }
            is DownloadPageEvent.Fail -> when (from) {
                DownloadPageStatus.DOWNLOADING -> accept(
                    DownloadPageStatus.FAILED,
                    listOf(DownloadPageEffect.SetErrorMessage(event.reason)),
                )
                else -> DownloadPageTransition.Rejected(rejection)
            }
            DownloadPageEvent.Retry -> when (from) {
                DownloadPageStatus.FAILED -> accept(
                    DownloadPageStatus.PENDING,
                    listOf(
                        DownloadPageEffect.SetErrorMessage(null),
                        DownloadPageEffect.ClearFile,
                    ),
                )
                else -> DownloadPageTransition.Rejected(rejection)
            }
            DownloadPageEvent.Reset -> when (from) {
                DownloadPageStatus.FAILED,
                DownloadPageStatus.DOWNLOADING,
                DownloadPageStatus.DONE,
                -> accept(
                    DownloadPageStatus.PENDING,
                    listOf(
                        DownloadPageEffect.SetErrorMessage(null),
                        DownloadPageEffect.ClearFile,
                    ),
                    attemptCount = 0,
                )
                else -> DownloadPageTransition.Rejected(rejection)
            }
            is DownloadPageEvent.ReconcileDone -> when (from) {
                DownloadPageStatus.PENDING,
                DownloadPageStatus.DOWNLOADING,
                DownloadPageStatus.FAILED,
                -> accept(
                    DownloadPageStatus.DONE,
                    listOf(
                        DownloadPageEffect.SetErrorMessage(null),
                        DownloadPageEffect.AttachFile(event.filePath, event.sizeBytes),
                    ),
                )
                else -> DownloadPageTransition.Rejected(rejection)
            }
        }
    }
}

object DownloadRetryPolicy {
    const val MAX_AUTO_RETRIES = 3
    const val MAX_PAGE_ATTEMPTS = 3
    const val BASE_BACKOFF_MILLIS = 500L
    const val MAX_BACKOFF_MILLIS = 30_000L

    fun canAutoRetry(retryCount: Int): Boolean = retryCount < MAX_AUTO_RETRIES

    fun canAttemptPage(attemptCount: Int): Boolean = attemptCount < MAX_PAGE_ATTEMPTS

    /** Exponential backoff matching the network retry policy (500ms base, 30s cap). */
    fun backoffMillis(failedAttempt: Int): Long {
        val exponent = (failedAttempt - 1).coerceIn(0, 16)
        return (BASE_BACKOFF_MILLIS shl exponent).coerceAtMost(MAX_BACKOFF_MILLIS)
    }
}

object DownloadErrors {
    const val MISSING_FILES = "missing_files"
    const val TASK_NOT_DOWNLOADING = "task_not_downloading"
    const val RETRY_LIMIT_REACHED = "retry_limit_reached"
    const val PAGE_FAILED = "page_failed"
    const val TASK_MISSING = "download_task_missing"
    const val TASK_INVALID_TITLE = "download_task_invalid_title"
    const val LABEL_MISSING = "download_label_missing"
    const val LABEL_PROTECTED = "download_label_protected"
    const val LABEL_DUPLICATE = "download_label_duplicate"
    const val LABEL_INVALID_NAME = "download_label_invalid_name"
    const val ARCHIVE_UNSUPPORTED_FORMAT = "download_import_unsupported_format"
    const val ARCHIVE_CORRUPT = "download_import_corrupt"
    const val ARCHIVE_PATH_TRAVERSAL = "download_import_path_traversal"
    const val ARCHIVE_TOO_MANY_ENTRIES = "download_import_too_many_entries"
    const val ARCHIVE_TOO_LARGE = "download_import_too_large"
    const val ARCHIVE_INVALID_IMAGE = "download_import_invalid_image"
    const val ARCHIVE_EMPTY = "download_import_empty"
    const val ARCHIVE_ALREADY_IMPORTED = "download_archive_already_imported"
    const val ARCHIVE_INSUFFICIENT_FUNDS = "download_archive_insufficient_funds"
    const val ARCHIVE_LINK_EXPIRED = "download_archive_link_expired"
    const val ARCHIVE_HATH_UNAVAILABLE = "download_archive_hath_unavailable"
    const val ARCHIVE_NOT_READY = "download_archive_not_ready"
    const val ARCHIVE_INSUFFICIENT_SPACE = "download_archive_insufficient_space"
    const val ARCHIVE_DOWNLOAD_FAILED = "download_archive_download_failed"
    const val ARCHIVE_REQUEST_FAILED = "download_archive_request_failed"
    const val IMPORT_INVALID_PAGES = "download_import_invalid_pages"
    const val IMPORT_FAILED = "download_import_failed"
}

enum class DownloadRejectionScope {
    TASK,
    PAGE,
}

data class DownloadRejectionRecord(
    val scope: DownloadRejectionScope,
    val taskId: Long,
    val pageIndex: Int? = null,
    val from: String,
    val event: String,
    val reason: DownloadRejectionReason,
    val detail: String,
)

fun DownloadTaskRejection.toRecord(taskId: Long): DownloadRejectionRecord = DownloadRejectionRecord(
    scope = DownloadRejectionScope.TASK,
    taskId = taskId,
    from = from.name,
    event = event.label(),
    reason = reason,
    detail = detail,
)

fun DownloadPageRejection.toRecord(taskId: Long, pageIndex: Int?): DownloadRejectionRecord =
    DownloadRejectionRecord(
        scope = DownloadRejectionScope.PAGE,
        taskId = taskId,
        pageIndex = pageIndex,
        from = from.name,
        event = event.label(),
        reason = reason,
        detail = detail,
    )

sealed interface DownloadTaskUpdate {
    data class Applied(
        val task: DownloadTask,
        val effects: List<DownloadTaskEffect>,
    ) : DownloadTaskUpdate

    data class Rejected(val rejection: DownloadTaskRejection) : DownloadTaskUpdate
}

sealed interface DownloadPageUpdate {
    data class Applied(
        val page: DownloadPage,
        val task: DownloadTask,
        val effects: List<DownloadPageEffect>,
        val taskCompleted: Boolean = false,
    ) : DownloadPageUpdate

    data class Rejected(val rejection: DownloadPageRejection) : DownloadPageUpdate
}

private fun DownloadTaskEvent.label(): String = when (this) {
    DownloadTaskEvent.Start -> "Start"
    DownloadTaskEvent.Resolved -> "Resolved"
    DownloadTaskEvent.Pause -> "Pause"
    DownloadTaskEvent.Resume -> "Resume"
    DownloadTaskEvent.Complete -> "Complete"
    is DownloadTaskEvent.Fail -> "Fail"
    DownloadTaskEvent.Cancel -> "Cancel"
    DownloadTaskEvent.Retry -> "Retry"
    DownloadTaskEvent.AutoRetry -> "AutoRetry"
    DownloadTaskEvent.ReconcileInterrupted -> "ReconcileInterrupted"
    is DownloadTaskEvent.ReconcileMissingFiles -> "ReconcileMissingFiles"
    DownloadTaskEvent.ReconcileComplete -> "ReconcileComplete"
}

private fun DownloadPageEvent.label(): String = when (this) {
    DownloadPageEvent.Start -> "Start"
    is DownloadPageEvent.Complete -> "Complete"
    is DownloadPageEvent.Fail -> "Fail"
    DownloadPageEvent.Retry -> "Retry"
    DownloadPageEvent.Reset -> "Reset"
    is DownloadPageEvent.ReconcileDone -> "ReconcileDone"
}
