package com.emaki.feature.downloads

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadFormattingLocaleTest {
    @Test
    fun byteFormattingFollowsDefaultLocale() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals("1,5 MB", formatDownloadBytes(1_500_000))
            Locale.setDefault(Locale.US)
            assertEquals("1.5 MB", formatDownloadBytes(1_500_000))
        } finally {
            Locale.setDefault(original)
        }
    }
}
