package com.emaki.download

import android.annotation.SuppressLint
import android.content.Context
import android.os.PowerManager

/** Keeps the CPU awake while the foreground download engine is actively transferring pages. */
interface DownloadWakeLock {
    fun acquire()

    fun release()
}

class AndroidDownloadWakeLock(context: Context) : DownloadWakeLock {
    private val powerManager: PowerManager? =
        context.applicationContext.getSystemService(PowerManager::class.java)
    private val wakeLock: PowerManager.WakeLock? =
        powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Emaki:download")
    private var held = false

    @SuppressLint("WakelockTimeout")
    override fun acquire() {
        val lock = wakeLock ?: return
        synchronized(this) {
            if (held) return
            runCatching {
                lock.setReferenceCounted(false)
                lock.acquire(WAKE_LOCK_TIMEOUT_MILLIS)
            }.onSuccess { held = true }
        }
    }

    override fun release() {
        val lock = wakeLock ?: return
        synchronized(this) {
            if (!held) return
            held = false
            runCatching { if (lock.isHeld) lock.release() }
        }
    }

    private companion object {
        const val WAKE_LOCK_TIMEOUT_MILLIS = 10 * 60 * 1000L
    }
}
