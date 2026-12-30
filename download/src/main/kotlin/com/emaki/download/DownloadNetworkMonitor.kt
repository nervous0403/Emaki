package com.emaki.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Connectivity signal watched by the download engine to pause/retry around offline periods. */
interface DownloadNetworkMonitor {
    val isOnline: StateFlow<Boolean>

    fun start()

    fun stop()
}

/** ConnectivityManager-backed monitor; fails open when the manager/permission is unavailable. */
class AndroidDownloadNetworkMonitor(context: Context) : DownloadNetworkMonitor {
    private val appContext = context.applicationContext
    private val connectivityManager: ConnectivityManager? =
        appContext.getSystemService(ConnectivityManager::class.java)
    private val lock = Any()
    private val _isOnline = MutableStateFlow(isCurrentlyOnline())
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()
    private var registeredCallback: ConnectivityManager.NetworkCallback? = null

    override fun start() {
        synchronized(lock) {
            if (registeredCallback != null) return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = refresh()

                override fun onLost(network: Network) = refresh()

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) = refresh()
            }
            val registered = runCatching {
                connectivityManager?.registerDefaultNetworkCallback(callback)
            }.isSuccess
            if (registered) registeredCallback = callback
            _isOnline.value = isCurrentlyOnline()
        }
    }

    override fun stop() {
        synchronized(lock) {
            registeredCallback?.let { callback ->
                runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
            }
            registeredCallback = null
            _isOnline.value = isCurrentlyOnline()
        }
    }

    private fun refresh() {
        _isOnline.value = isCurrentlyOnline()
    }

    private fun isCurrentlyOnline(): Boolean {
        val manager = connectivityManager ?: return true
        return try {
            val network = manager.activeNetwork ?: return false
            val capabilities = manager.getNetworkCapabilities(network) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: SecurityException) {
            true
        }
    }
}
