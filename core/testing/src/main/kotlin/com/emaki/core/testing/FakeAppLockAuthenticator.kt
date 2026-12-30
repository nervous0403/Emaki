package com.emaki.core.testing

import com.emaki.domain.security.AppLockAuthenticator
import com.emaki.domain.security.LockAuthResult

/** Scriptable [AppLockAuthenticator] for onboarding and app-lock tests. */
class FakeAppLockAuthenticator(
    var onAuthenticate: suspend () -> LockAuthResult = { LockAuthResult.Succeeded },
) : AppLockAuthenticator {
    private val queued = ArrayDeque<LockAuthResult>()

    var attempts: Int = 0
        private set

    fun enqueue(vararg results: LockAuthResult) {
        queued.addAll(results)
    }

    override suspend fun authenticate(): LockAuthResult {
        attempts += 1
        return queued.removeFirstOrNull() ?: onAuthenticate()
    }
}
