package com.emaki.domain.update

import com.emaki.core.common.result.AppResult

/** Public repository metadata for the About page and the GitHub Releases update check. */
object EmakiProject {
    const val REPO_URL: String = "https://github.com/nervous0403/Emaki"
    const val REPO_SHORT_NAME: String = "nervous0403/Emaki"
    const val LATEST_RELEASE_API_URL: String = "https://api.github.com/repos/nervous0403/Emaki/releases/latest"
    const val RELEASES_URL: String = "https://github.com/nervous0403/Emaki/releases"
}

data class AppReleaseInfo(
    /** Normalized version (e.g. `1.2.0` or `1.2.0-rc.1`) extracted from the release tag. */
    val version: String,
    val tagName: String,
    val name: String? = null,
    val notes: String? = null,
    val releaseUrl: String? = null,
    val downloadUrl: String? = null,
    val publishedAt: String? = null,
)

interface AppUpdateRepository {
    /** Fetches the latest published GitHub release; failures map to [com.emaki.core.common.result.AppError]. */
    suspend fun checkLatestRelease(): AppResult<AppReleaseInfo>
}

/**
 * Compares the release versions used by Emaki (`MAJOR.MINOR.PATCH` with optional `-rc.N`).
 * Release candidates sort before the final release, mirroring the `version.properties` formula.
 */
object AppVersionRules {
    private val PATTERN = Regex("""^v?(\d+)\.(\d+)\.(\d+)(?:-rc\.([1-8]))?$""", RegexOption.IGNORE_CASE)

    fun normalize(raw: String): String? {
        val match = PATTERN.matchEntire(raw.trim()) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: return null
        val patch = match.groupValues[3].toIntOrNull() ?: return null
        val rc = match.groupValues[4].toIntOrNull()
        val base = "$major.$minor.$patch"
        return if (rc != null) "$base-rc.$rc" else base
    }

    /** Returns >0 when [candidate] is newer than [current], <0 when older, 0 when equal, null if unparsable. */
    fun compare(current: String, candidate: String): Int? {
        val a = parse(current) ?: return null
        val b = parse(candidate) ?: return null
        return compareValuesBy(b, a, { it.major }, { it.minor }, { it.patch }, { it.stage })
    }

    fun isNewer(current: String, candidate: String): Boolean = (compare(current, candidate) ?: 0) > 0

    private data class Version(
        val major: Int,
        val minor: Int,
        val patch: Int,
        /** 1..8 for `-rc.N`, 9 for a final release. */
        val stage: Int,
    )

    private fun parse(raw: String): Version? {
        val match = PATTERN.matchEntire(raw.trim()) ?: return null
        return Version(
            major = match.groupValues[1].toIntOrNull() ?: return null,
            minor = match.groupValues[2].toIntOrNull() ?: return null,
            patch = match.groupValues[3].toIntOrNull() ?: return null,
            stage = match.groupValues[4].toIntOrNull() ?: 9,
        )
    }
}
