package com.emaki.domain.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadStateMachineTest {
    private val allTaskEvents: List<DownloadTaskEvent> = listOf(
        DownloadTaskEvent.Start,
        DownloadTaskEvent.Resolved,
        DownloadTaskEvent.Pause,
        DownloadTaskEvent.Resume,
        DownloadTaskEvent.Complete,
        DownloadTaskEvent.Fail("boom"),
        DownloadTaskEvent.Cancel,
        DownloadTaskEvent.Retry,
        DownloadTaskEvent.AutoRetry,
        DownloadTaskEvent.ReconcileInterrupted,
        DownloadTaskEvent.ReconcileMissingFiles(),
        DownloadTaskEvent.ReconcileComplete,
    )

    private val expectedTaskTransitions: Map<DownloadTaskStatus, Map<DownloadTaskEvent, DownloadTaskStatus>> = mapOf(
        DownloadTaskStatus.QUEUED to mapOf(
            DownloadTaskEvent.Start to DownloadTaskStatus.RESOLVING,
            DownloadTaskEvent.Cancel to DownloadTaskStatus.CANCELED,
            DownloadTaskEvent.ReconcileComplete to DownloadTaskStatus.COMPLETED,
        ),
        DownloadTaskStatus.RESOLVING to mapOf(
            DownloadTaskEvent.Resolved to DownloadTaskStatus.DOWNLOADING,
            DownloadTaskEvent.Fail("boom") to DownloadTaskStatus.FAILED,
            DownloadTaskEvent.Cancel to DownloadTaskStatus.CANCELED,
            DownloadTaskEvent.ReconcileInterrupted to DownloadTaskStatus.QUEUED,
            DownloadTaskEvent.ReconcileComplete to DownloadTaskStatus.COMPLETED,
        ),
        DownloadTaskStatus.DOWNLOADING to mapOf(
            DownloadTaskEvent.Pause to DownloadTaskStatus.PAUSED,
            DownloadTaskEvent.Complete to DownloadTaskStatus.COMPLETED,
            DownloadTaskEvent.Fail("boom") to DownloadTaskStatus.FAILED,
            DownloadTaskEvent.Cancel to DownloadTaskStatus.CANCELED,
            DownloadTaskEvent.ReconcileInterrupted to DownloadTaskStatus.QUEUED,
            DownloadTaskEvent.ReconcileComplete to DownloadTaskStatus.COMPLETED,
        ),
        DownloadTaskStatus.PAUSED to mapOf(
            DownloadTaskEvent.Resume to DownloadTaskStatus.DOWNLOADING,
            DownloadTaskEvent.Cancel to DownloadTaskStatus.CANCELED,
            DownloadTaskEvent.ReconcileComplete to DownloadTaskStatus.COMPLETED,
        ),
        DownloadTaskStatus.COMPLETED to mapOf(
            DownloadTaskEvent.ReconcileMissingFiles() to DownloadTaskStatus.FAILED,
        ),
        DownloadTaskStatus.FAILED to mapOf(
            DownloadTaskEvent.Retry to DownloadTaskStatus.QUEUED,
            DownloadTaskEvent.AutoRetry to DownloadTaskStatus.QUEUED,
            DownloadTaskEvent.Cancel to DownloadTaskStatus.CANCELED,
            DownloadTaskEvent.ReconcileComplete to DownloadTaskStatus.COMPLETED,
        ),
        DownloadTaskStatus.CANCELED to emptyMap(),
    )

    @Test
    fun taskTransitionTableAcceptsOnlyListedPairsAndRejectsEverythingElse() {
        DownloadTaskStatus.entries.forEach { status ->
            val allowed = expectedTaskTransitions.getValue(status)
            allTaskEvents.forEach { event ->
                val transition = DownloadTaskStateMachine.transition(
                    DownloadTaskMachineState(status = status),
                    event,
                )
                val expectedTarget = allowed[event]
                if (expectedTarget != null) {
                    assertTrue(
                        "$status + ${event.labelForTest()} should be accepted",
                        transition is DownloadTaskTransition.Accepted,
                    )
                    val accepted = transition as DownloadTaskTransition.Accepted
                    assertEquals(expectedTarget, accepted.to.status)
                    assertEquals(status, accepted.from.status)
                } else {
                    assertTrue(
                        "$status + ${event.labelForTest()} should be rejected",
                        transition is DownloadTaskTransition.Rejected,
                    )
                    val rejected = (transition as DownloadTaskTransition.Rejected).rejection
                    assertEquals(status, rejected.from)
                    assertEquals(event, rejected.event)
                    assertEquals(DownloadRejectionReason.ILLEGAL_TRANSITION, rejected.reason)
                    assertTrue(rejected.detail.isNotBlank())
                }
            }
        }
    }

    @Test
    fun taskEffectsDescribeCompletionFailurePauseCancelAndRetry() {
        val start = DownloadTaskStateMachine.transition(
            DownloadTaskMachineState(DownloadTaskStatus.QUEUED),
            DownloadTaskEvent.Start,
        ) as DownloadTaskTransition.Accepted
        assertEquals(listOf(DownloadTaskEffect.SetErrorMessage(null)), start.effects)

        val pause = DownloadTaskStateMachine.transition(
            DownloadTaskMachineState(DownloadTaskStatus.DOWNLOADING),
            DownloadTaskEvent.Pause,
        ) as DownloadTaskTransition.Accepted
        assertEquals(listOf(DownloadTaskEffect.ResetInFlightPages), pause.effects)

        val complete = DownloadTaskStateMachine.transition(
            DownloadTaskMachineState(DownloadTaskStatus.DOWNLOADING),
            DownloadTaskEvent.Complete,
        ) as DownloadTaskTransition.Accepted
        assertEquals(
            listOf(DownloadTaskEffect.SetErrorMessage(null), DownloadTaskEffect.SetCompletedAt),
            complete.effects,
        )

        val fail = DownloadTaskStateMachine.transition(
            DownloadTaskMachineState(DownloadTaskStatus.DOWNLOADING, retryCount = 2),
            DownloadTaskEvent.Fail("network down"),
        ) as DownloadTaskTransition.Accepted
        assertEquals(DownloadTaskStatus.FAILED, fail.to.status)
        assertEquals(2, fail.to.retryCount)
        assertTrue(fail.effects.contains(DownloadTaskEffect.SetErrorMessage("network down")))
        assertTrue(fail.effects.contains(DownloadTaskEffect.ResetInFlightPages))

        val cancel = DownloadTaskStateMachine.transition(
            DownloadTaskMachineState(DownloadTaskStatus.PAUSED),
            DownloadTaskEvent.Cancel,
        ) as DownloadTaskTransition.Accepted
        assertEquals(DownloadTaskStatus.CANCELED, cancel.to.status)
        assertTrue(cancel.effects.contains(DownloadTaskEffect.ResetAllPages))
        assertTrue(cancel.effects.contains(DownloadTaskEffect.CleanupFiles(DownloadCleanupScope.CANCEL)))

        val retry = DownloadTaskStateMachine.transition(
            DownloadTaskMachineState(DownloadTaskStatus.FAILED, retryCount = 3),
            DownloadTaskEvent.Retry,
        ) as DownloadTaskTransition.Accepted
        assertEquals(DownloadTaskStatus.QUEUED, retry.to.status)
        assertEquals(0, retry.to.retryCount)
        assertTrue(retry.effects.contains(DownloadTaskEffect.ResetFailedPages(resetAttempts = true)))
        assertTrue(retry.effects.contains(DownloadTaskEffect.ClearCompletedAt))
    }

    @Test
    fun autoRetryIncrementsUpToLimitThenRejectsAndManualRetryResets() {
        var state = DownloadTaskMachineState(DownloadTaskStatus.FAILED, retryCount = 0)
        repeat(DownloadRetryPolicy.MAX_AUTO_RETRIES) { index ->
            val transition = DownloadTaskStateMachine.transition(state, DownloadTaskEvent.AutoRetry)
            assertTrue(transition is DownloadTaskTransition.Accepted)
            val accepted = transition as DownloadTaskTransition.Accepted
            assertEquals(index + 1, accepted.to.retryCount)
            assertEquals(DownloadTaskStatus.QUEUED, accepted.to.status)
            assertTrue(accepted.effects.contains(DownloadTaskEffect.ResetFailedPages(resetAttempts = false)))
            state = DownloadTaskMachineState(DownloadTaskStatus.FAILED, retryCount = accepted.to.retryCount)
        }

        val rejected = DownloadTaskStateMachine.transition(state, DownloadTaskEvent.AutoRetry)
        assertTrue(rejected is DownloadTaskTransition.Rejected)
        val rejection = (rejected as DownloadTaskTransition.Rejected).rejection
        assertEquals(DownloadRejectionReason.RETRY_LIMIT_REACHED, rejection.reason)
        assertEquals(DownloadTaskStatus.FAILED, rejection.from)

        val manual = DownloadTaskStateMachine.transition(state, DownloadTaskEvent.Retry)
        assertTrue(manual is DownloadTaskTransition.Accepted)
        assertEquals(0, (manual as DownloadTaskTransition.Accepted).to.retryCount)
    }

    @Test
    fun reconcileEventsRepairCompletedMissingFilesInterruptionsAndFullPages() {
        val missing = DownloadTaskStateMachine.transition(
            DownloadTaskMachineState(DownloadTaskStatus.COMPLETED, retryCount = 2),
            DownloadTaskEvent.ReconcileMissingFiles(),
        ) as DownloadTaskTransition.Accepted
        assertEquals(DownloadTaskStatus.FAILED, missing.to.status)
        assertEquals(0, missing.to.retryCount)
        assertTrue(missing.effects.contains(DownloadTaskEffect.SetErrorMessage(DownloadErrors.MISSING_FILES)))
        assertTrue(missing.effects.contains(DownloadTaskEffect.ClearCompletedAt))
        assertTrue(missing.effects.contains(DownloadTaskEffect.ResetFailedPages(resetAttempts = true)))

        val interrupted = DownloadTaskStateMachine.transition(
            DownloadTaskMachineState(DownloadTaskStatus.DOWNLOADING),
            DownloadTaskEvent.ReconcileInterrupted,
        ) as DownloadTaskTransition.Accepted
        assertEquals(DownloadTaskStatus.QUEUED, interrupted.to.status)
        assertTrue(interrupted.effects.contains(DownloadTaskEffect.ResetInFlightPages))

        val completed = DownloadTaskStateMachine.transition(
            DownloadTaskMachineState(DownloadTaskStatus.FAILED, retryCount = 1),
            DownloadTaskEvent.ReconcileComplete,
        ) as DownloadTaskTransition.Accepted
        assertEquals(DownloadTaskStatus.COMPLETED, completed.to.status)
        assertEquals(0, completed.to.retryCount)
        assertTrue(completed.effects.contains(DownloadTaskEffect.SetCompletedAt))
    }

    @Test
    fun pageTransitionTableAcceptsOnlyListedPairsAndConsumesAttemptOnStart() {
        val events = listOf(
            DownloadPageEvent.Start,
            DownloadPageEvent.Complete("/tmp/0.jpg", 120L),
            DownloadPageEvent.Fail("timeout"),
            DownloadPageEvent.Retry,
            DownloadPageEvent.Reset,
            DownloadPageEvent.ReconcileDone("/tmp/0.jpg", 120L),
        )
        val allowed: Map<DownloadPageStatus, Set<Class<*>>> = mapOf(
            DownloadPageStatus.PENDING to setOf(DownloadPageEvent.Start::class.java, DownloadPageEvent.ReconcileDone::class.java),
            DownloadPageStatus.DOWNLOADING to setOf(
                DownloadPageEvent.Complete::class.java,
                DownloadPageEvent.Fail::class.java,
                DownloadPageEvent.Reset::class.java,
                DownloadPageEvent.ReconcileDone::class.java,
            ),
            DownloadPageStatus.DONE to setOf(DownloadPageEvent.Reset::class.java),
            DownloadPageStatus.FAILED to setOf(
                DownloadPageEvent.Retry::class.java,
                DownloadPageEvent.Reset::class.java,
                DownloadPageEvent.ReconcileDone::class.java,
            ),
        )
        DownloadPageStatus.entries.forEach { status ->
            events.forEach { event ->
                val transition = DownloadPageStateMachine.transition(
                    DownloadPageMachineState(status, attemptCount = 1),
                    event,
                )
                if (event::class.java in allowed.getValue(status)) {
                    assertTrue("$status + $event should be accepted", transition is DownloadPageTransition.Accepted)
                } else {
                    val rejected = transition as DownloadPageTransition.Rejected
                    assertEquals(DownloadRejectionReason.ILLEGAL_TRANSITION, rejected.rejection.reason)
                    assertEquals(status, rejected.rejection.from)
                }
            }
        }

        val started = DownloadPageStateMachine.transition(
            DownloadPageMachineState(DownloadPageStatus.PENDING, attemptCount = 0),
            DownloadPageEvent.Start,
        ) as DownloadPageTransition.Accepted
        assertEquals(DownloadPageStatus.DOWNLOADING, started.to.status)
        assertEquals(1, started.to.attemptCount)

        val done = DownloadPageStateMachine.transition(
            DownloadPageMachineState(DownloadPageStatus.DOWNLOADING, attemptCount = 1),
            DownloadPageEvent.Complete("/tmp/0.jpg", 120L),
        ) as DownloadPageTransition.Accepted
        assertEquals(DownloadPageStatus.DONE, done.to.status)
        assertTrue(done.effects.contains(DownloadPageEffect.AttachFile("/tmp/0.jpg", 120L)))

        val failed = DownloadPageStateMachine.transition(
            DownloadPageMachineState(DownloadPageStatus.DOWNLOADING, attemptCount = 2),
            DownloadPageEvent.Fail("timeout"),
        ) as DownloadPageTransition.Accepted
        assertEquals(DownloadPageStatus.FAILED, failed.to.status)
        assertTrue(failed.effects.contains(DownloadPageEffect.SetErrorMessage("timeout")))

        val retry = DownloadPageStateMachine.transition(
            DownloadPageMachineState(DownloadPageStatus.FAILED, attemptCount = 2),
            DownloadPageEvent.Retry,
        ) as DownloadPageTransition.Accepted
        assertEquals(DownloadPageStatus.PENDING, retry.to.status)
        assertEquals(2, retry.to.attemptCount)

        val reset = DownloadPageStateMachine.transition(
            DownloadPageMachineState(DownloadPageStatus.DONE, attemptCount = 2),
            DownloadPageEvent.Reset,
        ) as DownloadPageTransition.Accepted
        assertEquals(DownloadPageStatus.PENDING, reset.to.status)
        assertEquals(0, reset.to.attemptCount)
        assertTrue(reset.effects.contains(DownloadPageEffect.ClearFile))
    }

    @Test
    fun pageAttemptLimitRejectsStartUntilResetClearsAttempts() {
        val exhausted = DownloadPageMachineState(DownloadPageStatus.PENDING, attemptCount = 3)
        val rejected = DownloadPageStateMachine.transition(exhausted, DownloadPageEvent.Start)
        assertTrue(rejected is DownloadPageTransition.Rejected)
        assertEquals(
            DownloadRejectionReason.RETRY_LIMIT_REACHED,
            (rejected as DownloadPageTransition.Rejected).rejection.reason,
        )

        val failedExhausted = DownloadPageStateMachine.transition(
            exhausted.copy(status = DownloadPageStatus.FAILED),
            DownloadPageEvent.Retry,
        ) as DownloadPageTransition.Accepted
        assertEquals(3, failedExhausted.to.attemptCount)
        assertTrue(
            DownloadPageStateMachine.transition(failedExhausted.to, DownloadPageEvent.Start)
                is DownloadPageTransition.Rejected,
        )

        val reset = DownloadPageStateMachine.transition(
            exhausted.copy(status = DownloadPageStatus.FAILED),
            DownloadPageEvent.Reset,
        ) as DownloadPageTransition.Accepted
        assertEquals(0, reset.to.attemptCount)
        val restarted = DownloadPageStateMachine.transition(reset.to, DownloadPageEvent.Start)
        assertTrue(restarted is DownloadPageTransition.Accepted)
        assertEquals(1, (restarted as DownloadPageTransition.Accepted).to.attemptCount)
    }

    @Test
    fun retryPolicyBoundsAutoRetriesPageAttemptsAndBackoff() {
        assertTrue(DownloadRetryPolicy.canAutoRetry(0))
        assertTrue(DownloadRetryPolicy.canAutoRetry(2))
        assertEquals(false, DownloadRetryPolicy.canAutoRetry(3))
        assertTrue(DownloadRetryPolicy.canAttemptPage(0))
        assertTrue(DownloadRetryPolicy.canAttemptPage(2))
        assertEquals(false, DownloadRetryPolicy.canAttemptPage(3))
        assertEquals(500L, DownloadRetryPolicy.backoffMillis(1))
        assertEquals(1_000L, DownloadRetryPolicy.backoffMillis(2))
        assertEquals(2_000L, DownloadRetryPolicy.backoffMillis(3))
        assertEquals(30_000L, DownloadRetryPolicy.backoffMillis(20))
        assertEquals(500L, DownloadRetryPolicy.backoffMillis(0))
    }

    private fun DownloadTaskEvent.labelForTest(): String = toString().substringBefore('(')
}
