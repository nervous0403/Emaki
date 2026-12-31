package com.emaki.domain.maintenance

import com.emaki.domain.download.DownloadStorageNaming
import com.emaki.domain.settings.DownloadNamingRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadMigrationRulesTest {
    private fun target(id: Long, gid: Long, title: String) = MigrationFolderTarget(id, gid, title)

    @Test
    fun directoryNameAppliesEveryNamingRuleTemplate() {
        val task = target(7L, 123456L, "Sunset Anthology")
        assertEquals(
            "123456_Sunset Anthology",
            DownloadMigrationRules.directoryName(DownloadNamingRule.GID_AND_TITLE, task),
        )
        assertEquals(
            "Sunset Anthology",
            DownloadMigrationRules.directoryName(DownloadNamingRule.TITLE, task),
        )
        assertEquals(
            "Sunset Anthology_123456",
            DownloadMigrationRules.directoryName(DownloadNamingRule.TITLE_AND_GID, task),
        )
        assertEquals(
            "123456",
            DownloadMigrationRules.directoryName(DownloadNamingRule.GID_ONLY, task),
        )
    }

    @Test
    fun directoryNameSanitizesReservedAndControlCharacters() {
        val task = target(3L, 99L, "A/B\\C:D*E?F\"G<H>I|J\u0001\nK")
        val name = DownloadMigrationRules.directoryName(DownloadNamingRule.TITLE, task)
        assertEquals("A_B_C_D_E_F_G_H_I_J__K", name)
        listOf('/', '\\', ':', '*', '?', '"', '<', '>', '|', '\u0001', '\n').forEach { ch ->
            assertFalse("name must not contain $ch", name.contains(ch))
        }
    }

    @Test
    fun directoryNameLimitsLengthTrimsDotsAndFallsBackWhenBlank() {
        val long = "x".repeat(200)
        val longName = DownloadMigrationRules.directoryName(
            DownloadNamingRule.TITLE,
            target(5L, 1L, long),
        )
        assertEquals(DownloadMigrationRules.MAX_DIRECTORY_NAME_LENGTH, longName.length)

        val dots = DownloadMigrationRules.directoryName(
            DownloadNamingRule.TITLE,
            target(5L, 1L, "  ...trimmed...  "),
        )
        assertEquals("trimmed", dots)

        val blank = DownloadMigrationRules.directoryName(
            DownloadNamingRule.TITLE,
            target(42L, 1L, "   "),
        )
        assertEquals(DownloadStorageNaming.folderName(42L), blank)
    }

    @Test
    fun assignDirectoryNamesDeduplicatesCaseInsensitivelyWithTaskIdSuffix() {
        val names = DownloadMigrationRules.assignDirectoryNames(
            DownloadNamingRule.TITLE,
            listOf(
                target(1L, 10L, "Same Title"),
                target(2L, 11L, "same title"),
                target(3L, 12L, "unique"),
            ),
        )
        assertEquals("Same Title", names.getValue(1L))
        assertEquals("same title_2", names.getValue(2L))
        assertEquals("unique", names.getValue(3L))
        assertEquals(3, names.values.map { it.lowercase() }.distinct().size)
    }

    @Test
    fun pageFileNamePadsIndexAndOnlyAcceptsKnownImageExtensions() {
        assertEquals("page_0001.jpg", DownloadMigrationRules.pageFileName(0, "/x/task_1/page_0001.JPG"))
        assertEquals("page_0012.png", DownloadMigrationRules.pageFileName(11, "/x/page.png"))
        assertEquals("page_0003.webp", DownloadMigrationRules.pageFileName(2, "/x/page.webp"))
        assertEquals("page_0004.jpg", DownloadMigrationRules.pageFileName(3, "/x/page.bin"))
        assertEquals("page_0005.jpg", DownloadMigrationRules.pageFileName(4, "no-extension"))
    }

    @Test
    fun mimeTypeForMapsSupportedImageExtensions() {
        assertEquals("image/png", DownloadMigrationRules.mimeTypeFor("page_0001.png"))
        assertEquals("image/webp", DownloadMigrationRules.mimeTypeFor("page_0001.webp"))
        assertEquals("image/gif", DownloadMigrationRules.mimeTypeFor("page_0001.gif"))
        assertEquals("image/jpeg", DownloadMigrationRules.mimeTypeFor("page_0001.jpg"))
        assertEquals("image/jpeg", DownloadMigrationRules.mimeTypeFor("page_0001.jpeg"))
        assertTrue(DownloadMigrationRules.SAF_ROOT_FOLDER.isNotBlank())
    }
}
