package com.emaki.data.support

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class AndroidConnectivityCheckerTest {
    private lateinit var connectivityManager: ConnectivityManager
    private lateinit var checker: AndroidConnectivityChecker

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        connectivityManager = context.getSystemService(ConnectivityManager::class.java)
        checker = AndroidConnectivityChecker(context)
    }

    @Test
    fun reportsOnlineOnlyWhenActiveNetworkHasInternetCapability() {
        val network = connectivityManager.activeNetwork
        assertNotNull(network)
        val capabilities = ShadowNetworkCapabilities.newInstance()
        shadowOf(connectivityManager).setNetworkCapabilities(network!!, capabilities)
        assertFalse(checker.isOnline())

        shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        assertTrue(checker.isOnline())
    }

    @Test
    fun reportsOfflineWhenNoActiveNetwork() {
        shadowOf(connectivityManager).setDefaultNetworkActive(false)

        assertFalse(checker.isOnline())
    }
}
