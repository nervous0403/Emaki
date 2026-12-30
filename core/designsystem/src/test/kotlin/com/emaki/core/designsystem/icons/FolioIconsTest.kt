package com.emaki.core.designsystem.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolioIconsTest {
    @Test
    fun allPrototypeIconsBuild() {
        assertEquals(57, FolioIcons.all.size)
        FolioIcons.all.forEach { icon ->
            assertTrue("Icon name is empty", icon.name.isNotBlank())
            assertEquals(24f, icon.defaultWidth.value, 0.001f)
            assertEquals(24f, icon.defaultHeight.value, 0.001f)
            assertEquals(24f, icon.viewportWidth, 0.001f)
            assertEquals(24f, icon.viewportHeight, 0.001f)
            assertTrue("Icon has no paths: ${icon.name}", icon.root.size > 0)
        }
    }
}
