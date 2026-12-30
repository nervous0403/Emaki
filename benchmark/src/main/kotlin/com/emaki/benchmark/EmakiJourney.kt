package com.emaki.benchmark

import android.content.Intent
import android.net.Uri
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2

internal const val PACKAGE_NAME = "com.emaki.app"
private const val MAIN_ACTIVITY = "$PACKAGE_NAME.MainActivity"

// Explicit components: package-only implicit launches are flaky on the MuMu emulator shell.
internal fun launchIntent(): Intent =
    Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
        setClassName(PACKAGE_NAME, MAIN_ACTIVITY)
    }

internal fun deepLinkIntent(gid: Long = 1L, token: String = "abcdef"): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse("https://e-hentai.org/g/$gid/$token/")).apply {
        setClassName(PACKAGE_NAME, MAIN_ACTIVITY)
    }

/** Advances the first-launch onboarding flow when it is showing; no-op on later launches. */
internal fun UiDevice.completeOnboardingIfVisible() {
    var consent: UiObject2? = null
    val deadline = System.currentTimeMillis() + 15_000
    while (System.currentTimeMillis() < deadline) {
        consent = findObject(By.text("欢迎来到 Emaki")) ?: findObject(By.text("Welcome to Emaki"))
        if (consent != null) break
        // The bottom navigation label means the main shell is already on screen.
        if (findObject(By.text("画廊")) != null || findObject(By.text("Gallery")) != null) return
        Thread.sleep(100)
        waitForIdle()
    }
    if (consent == null) return
    consent.click()
    waitForIdle()
    clickText("我已年满 18 周岁，并同意使用条款与隐私说明", "I am at least 18 years old and agree to the terms and privacy notice")
    clickText("同意并继续", "Agree and continue")
    awaitText("选择站点", "Choose site")
    clickText("下一步", "Next")
    awaitText("选择外观", "Choose appearance")
    clickText("下一步", "Next")
    awaitText("隐私与安全", "Privacy and security")
    clickText("完成", "Finish")
    waitForIdle()
}

internal fun UiDevice.clickText(vararg texts: String) {
    val node = waitForText(*texts, timeoutMillis = 5_000)
        ?: error("UI text not found: ${texts.joinToString(" / ")}")
    node.click()
    waitForIdle()
}

internal fun UiDevice.awaitText(vararg texts: String): UiObject2 =
    waitForText(*texts, timeoutMillis = 5_000)
        ?: error("UI text not found: ${texts.joinToString(" / ")}")

internal fun UiDevice.waitForText(vararg texts: String, timeoutMillis: Long): UiObject2? {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (System.currentTimeMillis() < deadline) {
        for (text in texts) {
            findObject(By.text(text))?.let { return it }
        }
        Thread.sleep(100)
    }
    return null
}
