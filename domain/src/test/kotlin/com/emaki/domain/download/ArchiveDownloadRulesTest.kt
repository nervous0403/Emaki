package com.emaki.domain.download

import com.emaki.domain.gallery.ArchiveOption
import com.emaki.domain.gallery.ArchiveOptionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveDownloadRulesTest {
    @Test
    fun parsesSiteSizeLabels() {
        assertEquals(145.5 * 1024 * 1024, ArchiveDownloadRules.parseSizeBytes("145.5 MiB")!!.toDouble(), 1.0)
        assertEquals(6.79 * 1024 * 1024 * 1024, ArchiveDownloadRules.parseSizeBytes("6.79 GiB")!!.toDouble(), 1.0)
        assertEquals(1_048_576L, ArchiveDownloadRules.parseSizeBytes("1,024 KiB"))
        assertEquals(2048L, ArchiveDownloadRules.parseSizeBytes("2 KB"))
        assertNull(ArchiveDownloadRules.parseSizeBytes("Free"))
        assertNull(ArchiveDownloadRules.parseSizeBytes("N/A"))
        assertNull(ArchiveDownloadRules.parseSizeBytes(""))
        assertNull(ArchiveDownloadRules.parseSizeBytes(null))
    }

    @Test
    fun requiredSpaceCoversArchiveExtractionAndHeadroom() {
        val for145MiB = ArchiveDownloadRules.requiredSpaceBytes("145.5 MiB")
        val archiveBytes = 145.5 * 1024 * 1024
        assertEquals(
            (archiveBytes + archiveBytes * 2 + ArchiveDownloadRules.SPACE_HEADROOM_BYTES),
            for145MiB.toDouble(),
            2.0,
        )
        assertEquals(
            ArchiveDownloadRules.DEFAULT_ARCHIVE_BYTES * 3 + ArchiveDownloadRules.SPACE_HEADROOM_BYTES,
            ArchiveDownloadRules.requiredSpaceBytes("Free"),
        )
        val huge = ArchiveDownloadRules.requiredExtractSpaceBytes(900L * 1024 * 1024)
        assertEquals(
            900L * 1024 * 1024 + ArchiveImportRules.MAX_TOTAL_BYTES + ArchiveDownloadRules.SPACE_HEADROOM_BYTES,
            huge,
        )
    }

    @Test
    fun identifiesFreeAndPaidCosts() {
        val free = ArchiveOption(key = "org", label = "Original", cost = "Free!")
        val freeHath = ArchiveOption(key = "org", label = "Original", cost = "Free", kind = ArchiveOptionKind.HATH)
        val paid = ArchiveOption(key = "org", label = "Original", cost = "300 GP")
        val credits = ArchiveOption(key = "res", label = "Resample", cost = "25 Credits")
        val disabled = ArchiveOption(key = "2560", label = "2560x", cost = "N/A", enabled = false)

        assertTrue(ArchiveDownloadRules.isFreeCost("Free!"))
        assertTrue(ArchiveDownloadRules.isFreeCost("免费"))
        assertTrue(ArchiveDownloadRules.isFreeCost("0 GP"))
        assertTrue(ArchiveDownloadRules.isFreeCost(null))
        assertFalse(ArchiveDownloadRules.isFreeCost("300 GP"))
        assertFalse(ArchiveDownloadRules.isFreeCost("N/A"))
        assertFalse(ArchiveDownloadRules.requiresCostConfirmation(free))
        assertFalse(ArchiveDownloadRules.requiresCostConfirmation(freeHath))
        assertTrue(ArchiveDownloadRules.requiresCostConfirmation(paid))
        assertTrue(ArchiveDownloadRules.requiresCostConfirmation(credits))
        assertFalse(ArchiveDownloadRules.requiresCostConfirmation(disabled))
    }

    @Test
    fun buildsArchiveRequestFormsForDirectAndHathOptions() {
        assertEquals(
            listOf("dltype" to "org", "dlcheck" to "Download Original Archive"),
            ArchiveDownloadRules.requestForm(ArchiveOptionKind.DIRECT, "org", "Download Original Archive"),
        )
        assertEquals(
            listOf("dltype" to "res", "dlcheck" to "Download Archive"),
            ArchiveDownloadRules.requestForm(ArchiveOptionKind.DIRECT, "res", " "),
        )
        assertEquals(
            listOf("hathdl_xres" to "1280"),
            ArchiveDownloadRules.requestForm(ArchiveOptionKind.HATH, "1280", "1280x"),
        )
    }

    @Test
    fun detectsZipSignatureAndTaskStatusSemantics() {
        assertTrue(ArchiveDownloadRules.hasZipSignature("PK\u0003\u0004".toByteArray()))
        assertFalse(ArchiveDownloadRules.hasZipSignature("P".toByteArray()))
        assertFalse(ArchiveDownloadRules.hasZipSignature("<html>".toByteArray()))
        assertFalse(ArchiveDownloadRules.hasZipSignature(ByteArray(0)))

        val task = ArchiveDownloadTask(
            id = "t",
            gid = 1L,
            token = "tok",
            title = "Gallery",
            optionKey = "org",
            optionLabel = "Original",
            status = ArchiveDownloadStatus.DOWNLOADING,
            downloadedBytes = 25L,
            totalBytes = 100L,
        )
        assertEquals(0.25f, task.progress)
        assertNull(task.copy(totalBytes = null).progress)
        assertTrue(ArchiveDownloadStatus.WAITING.isActive)
        assertFalse(ArchiveDownloadStatus.WAITING.isTerminal)
        assertTrue(ArchiveDownloadStatus.COMPLETED.isTerminal)
        assertTrue(ArchiveDownloadStatus.FAILED.isTerminal)
        assertTrue(ArchiveDownloadStatus.CANCELED.isTerminal)
    }
}
