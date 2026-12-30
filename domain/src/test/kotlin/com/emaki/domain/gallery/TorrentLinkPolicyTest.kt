package com.emaki.domain.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TorrentLinkPolicyTest {
    private val hash = "0123456789abcdef0123456789abcdef01234567"

    @Test
    fun classifiesValidMagnetAndHttpsLinks() {
        assertEquals(
            TorrentLinkKind.MAGNET,
            TorrentLinkPolicy.classify("magnet:?xt=urn:btih:$hash"),
        )
        assertEquals(
            TorrentLinkKind.MAGNET,
            TorrentLinkPolicy.classify("magnet:?xt=urn:btih:${hash.uppercase()}&dn=Gallery&tr=udp://tracker"),
        )
        assertEquals(
            TorrentLinkKind.MAGNET,
            TorrentLinkPolicy.classify("magnet:?dn=x&xt=urn:btih:ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"),
        )
        assertEquals(
            TorrentLinkKind.WEB,
            TorrentLinkPolicy.classify("https://ehtracker.org/get/4307852/abc/file.torrent"),
        )
        assertEquals(
            TorrentLinkKind.WEB,
            TorrentLinkPolicy.classify("  https://example.org/torrent.torrent  "),
        )
        assertTrue(TorrentLinkPolicy.isAllowed("magnet:?xt=urn:btih:$hash"))
    }

    @Test
    fun rejectsUnknownSchemesAndMalformedLinks() {
        assertNull(TorrentLinkPolicy.classify(null))
        assertNull(TorrentLinkPolicy.classify(""))
        assertNull(TorrentLinkPolicy.classify("   "))
        assertNull(TorrentLinkPolicy.classify("javascript:alert(1)"))
        assertNull(TorrentLinkPolicy.classify("file:///sdcard/evil.torrent"))
        assertNull(TorrentLinkPolicy.classify("content://media/external/file/1"))
        assertNull(TorrentLinkPolicy.classify("intent://scan/#Intent;scheme=zxing;end"))
        assertNull(TorrentLinkPolicy.classify("magnet:?xt=urn:sha1:$hash"))
        assertNull(TorrentLinkPolicy.classify("magnet:?xt=urn:btih:short"))
        assertNull(TorrentLinkPolicy.classify("magnet:?xt=urn:btih:zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz"))
        assertNull(TorrentLinkPolicy.classify("magnet:?dn=no-hash"))
        assertNull(TorrentLinkPolicy.classify("http://ehtracker.org/get/1.torrent"))
        assertNull(TorrentLinkPolicy.classify("ftp://ehtracker.org/1.torrent"))
        assertNull(TorrentLinkPolicy.classify("https://"))
        assertNull(TorrentLinkPolicy.classify("https:///path"))
        assertFalse(TorrentLinkPolicy.isAllowed("magnet:?xt=urn:btih:abc"))
    }
}
