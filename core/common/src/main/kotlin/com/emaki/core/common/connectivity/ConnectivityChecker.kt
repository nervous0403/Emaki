package com.emaki.core.common.connectivity

/** Platform connectivity signal; implementations live in Android modules (data/app). */
fun interface ConnectivityChecker {
    fun isOnline(): Boolean
}
