package com.emaki.app.lock

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.emaki.app.R
import com.emaki.domain.security.AppLockAuthenticator
import com.emaki.domain.security.LockAuthResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * AndroidX BiometricPrompt implementation with device-credential fallback. The prompt can only
 * be hosted by the current [FragmentActivity], so MainActivity attaches itself on create.
 */
@Singleton
class BiometricAppLockAuthenticator @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AppLockAuthenticator {
    private var activityRef: WeakReference<FragmentActivity>? = null

    fun attach(activity: FragmentActivity) {
        activityRef = WeakReference(activity)
    }

    override suspend fun authenticate(): LockAuthResult = withContext(Dispatchers.Main.immediate) {
        val activity = activityRef?.get() ?: return@withContext LockAuthResult.Unavailable
        val allowed = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val manager = BiometricManager.from(context)
        if (manager.canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            return@withContext LockAuthResult.Unavailable
        }
        suspendCancellableCoroutine<LockAuthResult> { continuation ->
            var prompt: BiometricPrompt? = null
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (continuation.isActive) continuation.resume(LockAuthResult.Succeeded)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (continuation.isActive) {
                        continuation.resume(mapError(errorCode, errString))
                    }
                }

                override fun onAuthenticationFailed() {
                    // Rejected biometrics keep the system prompt open for another attempt;
                    // terminal failures arrive through onAuthenticationError.
                }
            }
            prompt = BiometricPrompt(
                activity,
                ContextCompat.getMainExecutor(activity),
                callback,
            )
            continuation.invokeOnCancellation { prompt?.cancelAuthentication() }
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(context.getString(R.string.app_lock_prompt_title))
                .setSubtitle(context.getString(R.string.app_lock_prompt_subtitle))
                .setAllowedAuthenticators(allowed)
                .build()
            try {
                prompt.authenticate(promptInfo)
            } catch (e: Exception) {
                if (continuation.isActive) {
                    continuation.resume(LockAuthResult.Error(e::class.simpleName))
                }
            }
        }
    }

    private fun mapError(errorCode: Int, errString: CharSequence?): LockAuthResult = when (errorCode) {
        BiometricPrompt.ERROR_USER_CANCELED,
        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
        BiometricPrompt.ERROR_CANCELED,
        -> LockAuthResult.Canceled

        BiometricPrompt.ERROR_LOCKOUT,
        BiometricPrompt.ERROR_LOCKOUT_PERMANENT,
        -> LockAuthResult.Failed

        BiometricPrompt.ERROR_NO_BIOMETRICS,
        BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
        BiometricPrompt.ERROR_HW_NOT_PRESENT,
        BiometricPrompt.ERROR_HW_UNAVAILABLE,
        -> LockAuthResult.Unavailable

        else -> LockAuthResult.Error(errString?.toString())
    }
}
