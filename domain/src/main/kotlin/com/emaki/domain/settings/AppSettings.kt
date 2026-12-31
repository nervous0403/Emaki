package com.emaki.domain.settings

enum class ThemeMode {
    SYSTEM,
    PAPER,
    INK,
    BLACK,
}

enum class AppLanguage {
    SYSTEM,
    ZH_CN,
    ZH_TW,
    EN,
}

/** Language used to render tag names and the tag popup; falls back to the original tag when untranslated. */
enum class TagDisplayMode {
    ENGLISH,
    CHINESE,
    BOTH,
}

enum class PageTurningMode {
    HORIZONTAL,
    VERTICAL,
    DOUBLE_PAGE,
}

enum class PageScaleMode {
    FIT_WIDTH,
    FIT_HEIGHT,
    ORIGINAL,
}

/** Transition style used when moving between pages in the reader. */
enum class PageTurnAnimation {
    /** Classic pager: pages sit edge to edge and follow the finger while swiping. */
    DEFAULT,
    /** The incoming page slides over the outgoing page, which stays in place. */
    COVER,
    /** The incoming page slides in while pushing the outgoing page out. */
    PUSH,
}

/** Default page turning mode and scale for a device class when no reading settings exist yet. */
object ReadingDefaults {
    const val WIDE_SCREEN_DP: Int = 600

    fun isWideScreen(smallestScreenWidthDp: Int, screenWidthDp: Int): Boolean =
        smallestScreenWidthDp >= WIDE_SCREEN_DP || screenWidthDp >= WIDE_SCREEN_DP

    fun forDevice(wideScreen: Boolean): ReadingSettings = ReadingSettings(
        pageTurningMode = if (wideScreen) PageTurningMode.DOUBLE_PAGE else PageTurningMode.HORIZONTAL,
        scaleMode = if (wideScreen) PageScaleMode.FIT_HEIGHT else PageScaleMode.FIT_WIDTH,
    )
}

enum class ReadingDirection {
    LEFT_TO_RIGHT,
    RIGHT_TO_LEFT,
}

enum class DownloadNamingRule(val template: String) {
    GID_AND_TITLE("{gid}_{title}"),
    TITLE("{title}"),
    TITLE_AND_GID("{title}_{gid}"),
    GID_ONLY("{gid}"),
}

enum class SiteChoice(val id: String) {
    EHENTAI("ehentai"),
    EXHENTAI("exhentai"),
}

enum class ImageSourceChoice(val id: String) {
    EHGT("ehgt"),
    HATH("hath"),
}

enum class ProxyMode {
    SYSTEM,
    NONE,
    MANUAL,
}

data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val galleryTitleLines: Int = DEFAULT_GALLERY_TITLE_LINES,
    val galleryColumns: Int = DEFAULT_GALLERY_COLUMNS,
    val tagDisplayMode: TagDisplayMode = TagDisplayMode.ENGLISH,
) {
    init {
        require(galleryTitleLines in GALLERY_TITLE_LINES_RANGE) {
            "galleryTitleLines must be in $GALLERY_TITLE_LINES_RANGE"
        }
        require(galleryColumns in GALLERY_COLUMNS_RANGE) {
            "galleryColumns must be in $GALLERY_COLUMNS_RANGE"
        }
    }

    companion object {
        val GALLERY_TITLE_LINES_RANGE: IntRange = 1..3
        const val DEFAULT_GALLERY_TITLE_LINES: Int = 1
        const val GALLERY_COLUMNS_AUTO: Int = 0
        val GALLERY_COLUMNS_RANGE: IntRange = GALLERY_COLUMNS_AUTO..6
        const val DEFAULT_GALLERY_COLUMNS: Int = GALLERY_COLUMNS_AUTO
        val GALLERY_COLUMNS_PHONE_OPTIONS: List<Int> = listOf(GALLERY_COLUMNS_AUTO, 1, 2, 3)
        val GALLERY_COLUMNS_WIDE_OPTIONS: List<Int> = listOf(GALLERY_COLUMNS_AUTO, 4, 5, 6)
    }
}

data class ReadingSettings(
    val pageTurningMode: PageTurningMode = PageTurningMode.DOUBLE_PAGE,
    val scaleMode: PageScaleMode = PageScaleMode.FIT_WIDTH,
    val direction: ReadingDirection = ReadingDirection.RIGHT_TO_LEFT,
    val brightnessPercent: Int = DEFAULT_BRIGHTNESS_PERCENT,
    val keepScreenOn: Boolean = true,
    val showStatusBar: Boolean = true,
    val volumeKeysTurnPage: Boolean = false,
    val preloadNextPage: Boolean = true,
    val cacheLimitMb: Int = DEFAULT_CACHE_LIMIT_MB,
    /** Auto page turn advances to the next page after [autoTurnIntervalSeconds]; pausable in the reader HUD. */
    val autoTurnEnabled: Boolean = false,
    val autoTurnIntervalSeconds: Int = DEFAULT_AUTO_TURN_INTERVAL_SECONDS,
    val pageTurnAnimation: PageTurnAnimation = PageTurnAnimation.DEFAULT,
) {
    init {
        require(brightnessPercent in BRIGHTNESS_RANGE) {
            "brightnessPercent must be in $BRIGHTNESS_RANGE"
        }
        require(cacheLimitMb in CACHE_LIMIT_RANGE) {
            "cacheLimitMb must be in $CACHE_LIMIT_RANGE"
        }
        require(autoTurnIntervalSeconds in AUTO_TURN_INTERVAL_RANGE) {
            "autoTurnIntervalSeconds must be in $AUTO_TURN_INTERVAL_RANGE"
        }
    }

    companion object {
        val BRIGHTNESS_RANGE: IntRange = 0..100
        const val DEFAULT_BRIGHTNESS_PERCENT: Int = 60
        val CACHE_LIMIT_RANGE: IntRange = 64..1024
        const val DEFAULT_CACHE_LIMIT_MB: Int = 256
        val CACHE_LIMIT_OPTIONS: List<Int> = listOf(128, 256, 512)
        val AUTO_TURN_INTERVAL_RANGE: IntRange = 2..60
        const val DEFAULT_AUTO_TURN_INTERVAL_SECONDS: Int = 5

        /** Maps the auto page turn interval range onto a 0..1 slider fraction. */
        fun autoTurnIntervalFraction(seconds: Int): Float {
            val clamped = seconds.coerceIn(AUTO_TURN_INTERVAL_RANGE)
            return (clamped - AUTO_TURN_INTERVAL_RANGE.first).toFloat() /
                (AUTO_TURN_INTERVAL_RANGE.last - AUTO_TURN_INTERVAL_RANGE.first).toFloat()
        }

        /** Maps a 0..1 slider fraction back onto whole seconds within the interval range. */
        fun autoTurnSecondsForFraction(fraction: Float): Int {
            val raw = AUTO_TURN_INTERVAL_RANGE.first +
                fraction.coerceIn(0f, 1f) * (AUTO_TURN_INTERVAL_RANGE.last - AUTO_TURN_INTERVAL_RANGE.first)
            return Math.round(raw).coerceIn(AUTO_TURN_INTERVAL_RANGE)
        }
    }
}

data class DownloadSettings(
    /**
     * Page-level concurrency inside the single active download task (1..8). The queue processes
     * one task at a time; this cap only limits in-flight page requests of that task. The persisted
     * key and settings/backup payload keep the historical `concurrentTasks` name for compatibility.
     */
    val concurrentTasks: Int = DEFAULT_CONCURRENT_TASKS,
    val storageLocation: String? = null,
    val namingRule: DownloadNamingRule = DownloadNamingRule.GID_AND_TITLE,
    val defaultLabelId: Long = DEFAULT_LABEL_ID,
) {
    init {
        require(concurrentTasks in CONCURRENT_TASK_RANGE) {
            "concurrentTasks must be in $CONCURRENT_TASK_RANGE"
        }
        require(storageLocation == null || storageLocation.isNotBlank()) {
            "storageLocation must not be blank"
        }
        require(defaultLabelId > 0) { "defaultLabelId must be > 0" }
    }

    companion object {
        val CONCURRENT_TASK_RANGE: IntRange = 1..8
        const val DEFAULT_CONCURRENT_TASKS: Int = 3

        /** Matches the seeded built-in default download label in `:core:database`. */
        const val DEFAULT_LABEL_ID: Long = 1L
    }
}

data class HostsOverrideEntry(
    val host: String,
    val addresses: List<String>,
) {
    init {
        require(host.isNotBlank()) { "host must not be blank" }
        require(addresses.isNotEmpty() && addresses.none { it.isBlank() }) {
            "addresses must contain non-blank entries"
        }
    }
}

data class NetworkSettings(
    val site: SiteChoice = SiteChoice.EHENTAI,
    val imageSource: ImageSourceChoice = ImageSourceChoice.EHGT,
    val dohEnabled: Boolean = false,
    val dohEndpoint: String = DEFAULT_DOH_ENDPOINT,
    val hostsOverrideEnabled: Boolean = false,
    val hostsOverrides: List<HostsOverrideEntry> = emptyList(),
    val builtInHostsEnabled: Boolean = true,
    val proxyMode: ProxyMode = ProxyMode.SYSTEM,
    val proxyHost: String? = null,
    val proxyPort: Int? = null,
) {
    init {
        require(dohEndpoint.isNotBlank()) { "dohEndpoint must not be blank" }
        require(proxyHost == null || proxyHost.isNotBlank()) { "proxyHost must not be blank" }
        require(proxyPort == null || proxyPort in PROXY_PORT_RANGE) {
            "proxyPort must be in $PROXY_PORT_RANGE"
        }
    }

    /** True when manual proxy mode has both a host and a port. */
    val manualProxyConfigured: Boolean
        get() = !proxyHost.isNullOrBlank() && proxyPort != null

    /** Incomplete manual proxy configuration falls back to the system proxy instead of guessing. */
    val proxyFallsBackToSystem: Boolean
        get() = proxyMode == ProxyMode.MANUAL && !manualProxyConfigured

    companion object {
        const val DEFAULT_DOH_ENDPOINT: String = "https://cloudflare-dns.com/dns-query"
        val PROXY_PORT_RANGE: IntRange = 1..65535
    }
}

data class OnboardingSettings(
    val consentVersion: Int = 0,
    val securityLockEnabled: Boolean = false,
    val telemetryEnabled: Boolean = false,
    val readerGuideSeen: Boolean = false,
) {
    init {
        require(consentVersion >= 0) { "consentVersion must be >= 0" }
    }

    /** True until the user has accepted the current terms version. */
    val requiresConsent: Boolean
        get() = consentVersion < CURRENT_CONSENT_VERSION

    companion object {
        /** Bump when the consent terms change so onboarding asks again. */
        const val CURRENT_CONSENT_VERSION: Int = 1
    }
}

data class AdvancedSettings(
    val verboseNetworkLogging: Boolean = false,
)

data class AppSettings(
    val appearance: AppearanceSettings = AppearanceSettings(),
    val reading: ReadingSettings = ReadingSettings(),
    val download: DownloadSettings = DownloadSettings(),
    val network: NetworkSettings = NetworkSettings(),
    val onboarding: OnboardingSettings = OnboardingSettings(),
    val advanced: AdvancedSettings = AdvancedSettings(),
)
