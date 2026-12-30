package com.emaki.data.support

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.emaki.core.common.connectivity.ConnectivityChecker

/** Connectivity signal backed by [ConnectivityManager]; fails open when permission is missing. */
class AndroidConnectivityChecker(context: Context) : ConnectivityChecker {
    private val connectivityManager: ConnectivityManager? =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    override fun isOnline(): Boolean {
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
