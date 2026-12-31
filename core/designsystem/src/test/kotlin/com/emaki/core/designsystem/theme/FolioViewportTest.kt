package com.emaki.core.designsystem.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class FolioViewportTest {
    @Test
    fun narrowerPhonesScaleDownToReferenceWidth() {
        assertEquals(360f / 390f, FolioViewport.compactScale(360f), 0.0001f)
        assertEquals(320f / 390f, FolioViewport.compactScale(320f), 0.0001f)
    }

    @Test
    fun referenceAndWiderViewportsKeepUnitScale() {
        assertEquals(1f, FolioViewport.compactScale(390f), 0f)
        assertEquals(1f, FolioViewport.compactScale(412f), 0f)
        assertEquals(1f, FolioViewport.compactScale(1280f), 0f)
    }

    @Test
    fun invalidWidthFallsBackToUnitScale() {
        assertEquals(1f, FolioViewport.compactScale(0f), 0f)
        assertEquals(1f, FolioViewport.compactScale(-10f), 0f)
    }

    @Test
    fun tinyWidthsAreClampedToMinimumScale() {
        assertEquals(FolioViewport.MinCompactScale, FolioViewport.compactScale(200f), 0f)
    }
}
