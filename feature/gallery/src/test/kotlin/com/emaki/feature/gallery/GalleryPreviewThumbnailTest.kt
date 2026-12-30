package com.emaki.feature.gallery

import com.emaki.domain.gallery.GalleryPreviewItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryPreviewThumbnailTest {
    private fun item(
        page: Int = 1,
        imageUrl: String = "https://example.invalid/sprite.webp",
        width: Int = 200,
        height: Int = 292,
        xOffset: Int = 0,
        yOffset: Int = 0,
    ) = GalleryPreviewItem(
        pageNumber = page,
        pageUrl = "https://example.invalid/s/$page",
        imageUrl = imageUrl,
        width = width,
        height = height,
        xOffset = xOffset,
        yOffset = yOffset,
    )

    @Test
    fun sharedSpriteItemsAreDetectedAsSpriteTiles() {
        assertTrue("shared sprite sheet URL implies a sprite tile", item(xOffset = 0).isSpriteTile(sharedUrlCount = 20))
        assertTrue("non-zero offset implies a sprite tile", item(xOffset = 200).isSpriteTile(sharedUrlCount = 1))
        assertTrue("non-zero vertical offset implies a sprite tile", item(yOffset = 100).isSpriteTile(sharedUrlCount = 1))
        assertFalse(
            "unique standalone thumbnail is not a sprite tile",
            item(imageUrl = "https://example.invalid/a.jpg").isSpriteTile(sharedUrlCount = 1),
        )
    }

    @Test
    fun previewAspectRatioFollowsSourceDimensions() {
        assertEquals(200f / 133f, item(width = 200, height = 133).previewAspectRatio(), 0.001f)
        assertEquals(200f / 292f, item(width = 200, height = 292).previewAspectRatio(), 0.001f)
        assertEquals(1280f / 1800f, item(width = 1280, height = 1800).previewAspectRatio(), 0.001f)
        assertEquals(2f / 3f, item(width = 0, height = 0).previewAspectRatio(), 0.001f)
    }
}
