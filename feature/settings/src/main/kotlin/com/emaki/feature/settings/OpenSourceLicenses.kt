package com.emaki.feature.settings

/**
 * Open-source license registry shown on the About page. [catalogAliases] map each group to the
 * `gradle/libs.versions.toml` library aliases it covers; `OpenSourceLicensesConsistencyTest`
 * asserts the runtime dependencies and this registry stay in sync.
 */
data class OpenSourceLicenseGroup(
    val id: String,
    val name: String,
    val license: String,
    val libraries: List<String>,
    val url: String,
    val catalogAliases: Set<String>,
)

object OpenSourceLicenses {
    const val APP_LICENSE: String = "GPL-3.0"

    val groups: List<OpenSourceLicenseGroup> = listOf(
        OpenSourceLicenseGroup(
            id = "emaki",
            name = "Emaki",
            license = APP_LICENSE,
            libraries = listOf("Emaki 应用本体"),
            url = "https://www.gnu.org/licenses/gpl-3.0.html",
            catalogAliases = emptySet(),
        ),
        OpenSourceLicenseGroup(
            id = "androidx",
            name = "AndroidX / Jetpack",
            license = "Apache-2.0",
            libraries = listOf(
                "Core KTX",
                "Activity",
                "Lifecycle",
                "Navigation 3",
                "Compose BOM / UI / Foundation / Animation",
                "Material 3 / Adaptive",
                "Room",
                "DataStore",
                "Paging",
                "WorkManager",
                "WebKit",
                "Biometric",
                "Profile Installer",
            ),
            url = "https://developer.android.com/jetpack/androidx",
            catalogAliases = setOf(
                "androidx-core-ktx",
                "androidx-activity-compose",
                "androidx-activity-ktx",
                "androidx-lifecycle-runtime-compose",
                "androidx-lifecycle-viewmodel-compose",
                "androidx-lifecycle-runtime-ktx",
                "androidx-lifecycle-viewmodel-ktx",
                "androidx-compose-bom",
                "androidx-compose-ui",
                "androidx-compose-ui-graphics",
                "androidx-compose-foundation",
                "androidx-compose-animation",
                "androidx-compose-material3",
                "androidx-compose-ui-tooling-preview",
                "androidx-navigation3-runtime",
                "androidx-navigation3-ui",
                "androidx-adaptive",
                "androidx-adaptive-layout",
                "androidx-adaptive-navigation",
                "androidx-adaptive-navigation-suite",
                "androidx-window-size",
                "androidx-room-runtime",
                "androidx-room-ktx",
                "androidx-datastore-preferences",
                "androidx-paging-runtime",
                "androidx-paging-compose",
                "androidx-work-runtime-ktx",
                "androidx-webkit",
                "androidx-biometric",
                "androidx-profileinstaller",
            ),
        ),
        OpenSourceLicenseGroup(
            id = "kotlin",
            name = "Kotlin & kotlinx",
            license = "Apache-2.0",
            libraries = listOf("Kotlin", "kotlinx.coroutines", "kotlinx.serialization"),
            url = "https://kotlinlang.org",
            catalogAliases = setOf(
                "kotlinx-coroutines-core",
                "kotlinx-coroutines-android",
                "kotlinx-serialization-json",
            ),
        ),
        OpenSourceLicenseGroup(
            id = "hilt",
            name = "Hilt / Dagger",
            license = "Apache-2.0",
            libraries = listOf("Hilt", "Dagger"),
            url = "https://dagger.dev/hilt/",
            catalogAliases = setOf("hilt-android"),
        ),
        OpenSourceLicenseGroup(
            id = "okhttp",
            name = "OkHttp",
            license = "Apache-2.0",
            libraries = listOf("OkHttp", "okhttp-dnsoverhttps"),
            url = "https://square.github.io/okhttp/",
            catalogAliases = setOf("okhttp", "okhttp-dnsoverhttps"),
        ),
        OpenSourceLicenseGroup(
            id = "coil",
            name = "Coil",
            license = "Apache-2.0",
            libraries = listOf("Coil Compose", "Coil Network OkHttp"),
            url = "https://coil-kt.github.io/coil/",
            catalogAliases = setOf("coil-compose", "coil-network-okhttp"),
        ),
        OpenSourceLicenseGroup(
            id = "jsoup",
            name = "jsoup",
            license = "MIT",
            libraries = listOf("jsoup"),
            url = "https://jsoup.org/",
            catalogAliases = setOf("jsoup"),
        ),
    )

    val allCatalogAliases: Set<String> = groups.flatMapTo(HashSet()) { it.catalogAliases }
}
