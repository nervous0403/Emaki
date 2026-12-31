package com.emaki.app.navigation

import android.net.Uri
import com.emaki.domain.gallery.GalleryLinkParser

data class GalleryDeepLink(
    val gid: Long,
    val token: String,
)

/** Parses official gallery detail links: `https://{e-hentai.org|exhentai.org}/g/<gid>/<token>/`. */
object DeepLinkParser {
    fun parseGallery(uri: Uri?): GalleryDeepLink? = parseGallery(uri?.toString())

    fun parseGallery(url: String?): GalleryDeepLink? =
        GalleryLinkParser.parseGalleryLink(url)?.let { GalleryDeepLink(it.gid, it.token) }
}
