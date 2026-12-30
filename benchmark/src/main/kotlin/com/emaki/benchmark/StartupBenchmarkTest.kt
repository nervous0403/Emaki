package com.emaki.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Macrobenchmark suite for the release-shaped `benchmark` variant (E8-03).
 *
 * The cold-start pair compares `CompilationMode.Partial` with `BaselineProfileMode.Require`
 * (verifies the embedded baseline profile is installed/usable) against `CompilationMode.None`
 * (interpreter/JIT only) so the profile effect is recorded rather than assumed. The emulator is
 * network-isolated, so detail-open covers the deep-link loading/error UI path; live feed scroll
 * and offline reader metrics are covered by instrumented performance tests in `:app`.
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmarkTest {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Before
    fun finishOnboardingOnce() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.executeShellCommand("am force-stop $PACKAGE_NAME")
        device.pressHome()
        device.executeShellCommand("am start -W -n $PACKAGE_NAME/com.emaki.app.MainActivity")
        device.waitForIdle()
        device.completeOnboardingIfVisible()
        device.executeShellCommand("am force-stop $PACKAGE_NAME")
        device.pressHome()
    }

    @Test
    fun coldStartupWithBaselineProfile() {
        benchmarkRule.measureRepeated(
            packageName = PACKAGE_NAME,
            metrics = listOf(StartupTimingMetric()),
            compilationMode = CompilationMode.Partial(
                baselineProfileMode = BaselineProfileMode.Require,
                warmupIterations = 0,
            ),
            startupMode = StartupMode.COLD,
            iterations = 5,
        ) {
            pressHome()
            startActivityAndWait(launchIntent())
        }
    }

    @Test
    fun coldStartupWithoutCompilation() {
        benchmarkRule.measureRepeated(
            packageName = PACKAGE_NAME,
            metrics = listOf(StartupTimingMetric()),
            compilationMode = CompilationMode.None(),
            startupMode = StartupMode.COLD,
            iterations = 5,
        ) {
            pressHome()
            startActivityAndWait(launchIntent())
        }
    }

    @Test
    fun detailDeepLinkOpenFrameTiming() {
        benchmarkRule.measureRepeated(
            packageName = PACKAGE_NAME,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.Partial(
                baselineProfileMode = BaselineProfileMode.Require,
                warmupIterations = 0,
            ),
            startupMode = StartupMode.COLD,
            iterations = 5,
            setupBlock = { pressHome() },
        ) {
            startActivityAndWait(deepLinkIntent())
            device.waitForIdle()
        }
    }
}
