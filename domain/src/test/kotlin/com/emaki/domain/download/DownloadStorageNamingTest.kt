package com.emaki.domain.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadStorageNamingTest {
    @Test
    fun folderNamesAreStableShortUuids() {
        assertEquals("1fbIQHCXUaXxIdRgB82QO6", DownloadStorageNaming.folderName(3L))
        assertEquals("7RwMthQu4WXXG2o24kMuhN", DownloadStorageNaming.folderName(42L))
        assertTrue(DownloadStorageNaming.isFolderName(DownloadStorageNaming.folderName(3L)))
    }

    @Test
    fun folderNamesStayUniqueBase62AndDoNotResembleLegacyTaskFolders() {
        val names = (1L..200L).map(DownloadStorageNaming::folderName)
        assertEquals(names.size, names.toSet().size)
        names.forEach { name ->
            assertEquals(22, name.length)
            assertTrue(name.all { it.isLetterOrDigit() })
            assertTrue(DownloadStorageNaming.isFolderName(name))
            assertFalse(name.startsWith("task_"))
        }
        assertFalse(DownloadStorageNaming.isFolderName("task_3"))
        assertFalse(DownloadStorageNaming.isFolderName("user_notes"))
    }
}
