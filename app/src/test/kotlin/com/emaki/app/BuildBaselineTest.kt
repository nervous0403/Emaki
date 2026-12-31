package com.emaki.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildBaselineTest {
    @Test
    fun debugBuildUsesSuffixedApplicationId() {
        assertEquals("com.emaki.app.debug", BuildConfig.APPLICATION_ID)
        assertTrue(BuildConfig.DEBUG)
    }

    @Test
    fun versionNameComesFromBuildConfig() {
        assertEquals("1.1.0", BuildConfig.VERSION_NAME)
        assertEquals(1001009, BuildConfig.VERSION_CODE)
    }
}
