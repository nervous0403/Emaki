package com.emaki.domain.security

/** Result of a device authentication attempt used by the app security lock. */
sealed interface LockAuthResult {
    data object Succeeded : LockAuthResult

    /** The credential or biometric was rejected (including system lockout). */
    data object Failed : LockAuthResult

    /** The user dismissed the prompt or pressed the negative button. */
    data object Canceled : LockAuthResult

    /** No biometric or device credential is available on this device. */
    data object Unavailable : LockAuthResult

    data class Error(val detail: String? = null) : LockAuthResult
}

/** Device authentication (biometric or device credential) backing the optional app lock. */
fun interface AppLockAuthenticator {
    suspend fun authenticate(): LockAuthResult
}
