package com.emaki.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Collects the baseline and startup profiles for release builds (E8-03).
 *
 * The target `benchmark` variant is unobfuscated on purpose: `BaselineProfileRule` requires real
 * class/method names, and R8 rewrites the saved rules when building the minified release APK.
 * Output files are pulled from the device and committed under `app/src/main/`.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGeneratorTest {
    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Test
    fun startupProfile() {
        baselineProfileRule.collect(
            packageName = PACKAGE_NAME,
            maxIterations = 3,
            stableIterations = 1,
            outputFilePrefix = "emaki-startup",
            includeInStartupProfile = true,
        ) {
            pressHome()
            startActivityAndWait(launchIntent())
            device.completeOnboardingIfVisible()
            device.waitForIdle()
        }
    }

    @Test
    fun criticalJourneyBaselineProfile() {
        baselineProfileRule.collect(
            packageName = PACKAGE_NAME,
            maxIterations = 3,
            stableIterations = 1,
            outputFilePrefix = "emaki-baseline",
            includeInStartupProfile = false,
        ) {
            pressHome()
            startActivityAndWait(launchIntent())
            device.completeOnboardingIfVisible()
            device.waitForIdle()

            // Gallery feed scroll. Live site content is unreachable from the network-isolated
            // emulator, so this exercises the Compose feed/skeleton scroll path; real-content
            // measurements are part of the E8-04 device matrix.
            val width = device.displayWidth
            val height = device.displayHeight
            repeat(3) {
                device.swipe(width / 2, height * 3 / 4, width / 2, height / 4, 12)
                device.waitForIdle()
            }

            // Gallery detail through the exported deep link (offline loads still traverse the
            // detail screen, loading state and error state).
            startActivityAndWait(deepLinkIntent())
            device.waitForIdle()
            device.waitForText("画廊详情", "Gallery Details", timeoutMillis = 2_000)

            // Back to the shell, then open Settings from the bottom navigation bar.
            startActivityAndWait(launchIntent())
            device.waitForIdle()
            device.clickText("设置", "Settings")
            device.waitForIdle()
        }
    }
}
