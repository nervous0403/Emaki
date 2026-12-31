package com.emaki.data.update

import com.emaki.domain.update.EmakiProject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GitHubReleaseParserTest {
    @Test
    fun parsesReleaseMetadataAndPrefersApkAsset() {
        val payload = """
            {
              "tag_name": "v1.2.0",
              "name": "Emaki 1.2.0",
              "body": "Fixes and reading animations",
              "html_url": "https://github.com/nervous0403/Emaki/releases/tag/v1.2.0",
              "published_at": "2026-12-30T08:00:00Z",
              "assets": [
                { "browser_download_url": "https://example.com/app-release.apk" },
                { "browser_download_url": "https://example.com/checksums.txt" }
              ]
            }
        """.trimIndent()

        val release = GitHubReleaseParser.parse(payload)
        assertEquals("1.2.0", release?.version)
        assertEquals("v1.2.0", release?.tagName)
        assertEquals("Emaki 1.2.0", release?.name)
        assertEquals("Fixes and reading animations", release?.notes)
        assertEquals("https://github.com/nervous0403/Emaki/releases/tag/v1.2.0", release?.releaseUrl)
        assertEquals("https://example.com/app-release.apk", release?.downloadUrl)
        assertEquals("2026-12-30T08:00:00Z", release?.publishedAt)
    }

    @Test
    fun fallsBackToReleasePageWhenNoApkAssetOrUrl() {
        val release = GitHubReleaseParser.parse("""{"tag_name":"1.1.0"}""")
        assertEquals("1.1.0", release?.version)
        assertEquals(EmakiProject.RELEASES_URL, release?.releaseUrl)
        assertEquals(EmakiProject.RELEASES_URL, release?.downloadUrl)
    }

    @Test
    fun rejectsMalformedOrTaglessPayloads() {
        assertNull(GitHubReleaseParser.parse("not json"))
        assertNull(GitHubReleaseParser.parse("[]"))
        assertNull(GitHubReleaseParser.parse("""{"name":"no tag"}"""))
    }
}
