import java.io.File
import java.util.Properties

plugins {
    id("emaki.android.application")
    id("emaki.android.compose")
    id("emaki.android.hilt")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

// Release version: single source of truth is <repo>/version.properties (E8-04), validated by
// ReleaseVersioningTest and tools/release/verify_version.sh.
val versionPropertiesFile = rootProject.file("version.properties")
check(versionPropertiesFile.isFile) { "Missing version.properties at repository root" }
val versionProperties = Properties().apply {
    versionPropertiesFile.inputStream().use { load(it) }
}
val emakiVersionName = versionProperties.getProperty("versionName")?.trim().orEmpty()
val emakiVersionCode = versionProperties.getProperty("versionCode")?.trim()?.toIntOrNull()
    ?: error("version.properties must define an integer versionCode")
check(emakiVersionName.isNotBlank()) { "version.properties must define versionName" }

// Release signing comes only from CI secrets (EMAKI_RELEASE_* env vars) or a local, gitignored
// keystore.properties. Without either, :app:assembleRelease keeps producing an unsigned APK.
val releaseSigning: Map<String, String>? = run {
    val envStore = System.getenv("EMAKI_RELEASE_KEYSTORE")?.trim().orEmpty()
    val envStorePassword = System.getenv("EMAKI_RELEASE_KEYSTORE_PASSWORD").orEmpty()
    val envKeyAlias = System.getenv("EMAKI_RELEASE_KEY_ALIAS")?.trim().orEmpty()
    val envKeyPassword = System.getenv("EMAKI_RELEASE_KEY_PASSWORD").orEmpty()
    val hasAnyEnv = listOf(envStore, envStorePassword, envKeyAlias, envKeyPassword).any { it.isNotEmpty() }
    val secretFile = rootProject.file("keystore.properties")
    when {
        envStore.isNotEmpty() && envStorePassword.isNotEmpty() && envKeyAlias.isNotEmpty() && envKeyPassword.isNotEmpty() ->
            mapOf(
                "storeFile" to envStore,
                "storePassword" to envStorePassword,
                "keyAlias" to envKeyAlias,
                "keyPassword" to envKeyPassword,
            )

        hasAnyEnv -> error(
            "Incomplete EMAKI_RELEASE_* signing environment: set EMAKI_RELEASE_KEYSTORE, " +
                "EMAKI_RELEASE_KEYSTORE_PASSWORD, EMAKI_RELEASE_KEY_ALIAS and EMAKI_RELEASE_KEY_PASSWORD",
        )

        secretFile.isFile -> {
            val props = Properties().apply { secretFile.inputStream().use { load(it) } }
            val storeFile = props.getProperty("storeFile")?.trim().orEmpty()
            val storePassword = props.getProperty("storePassword").orEmpty()
            val keyAlias = props.getProperty("keyAlias")?.trim().orEmpty()
            val keyPassword = props.getProperty("keyPassword").orEmpty()
            check(storeFile.isNotEmpty() && storePassword.isNotEmpty() && keyAlias.isNotEmpty() && keyPassword.isNotEmpty()) {
                "keystore.properties must define storeFile, storePassword, keyAlias and keyPassword"
            }
            mapOf(
                "storeFile" to storeFile,
                "storePassword" to storePassword,
                "keyAlias" to keyAlias,
                "keyPassword" to keyPassword,
            )
        }

        else -> null
    }
}
val releaseSigningFile: File? = releaseSigning?.let { values ->
    val raw = File(values.getValue("storeFile"))
    (if (raw.isAbsolute) raw else rootProject.file(values.getValue("storeFile"))).also { file ->
        check(file.isFile) { "Release keystore not found: ${file.path}" }
    }
}
if (releaseSigning == null) {
    logger.warn(
        "Emaki release signing is not configured (EMAKI_RELEASE_* env or keystore.properties); " +
            "release APK will be unsigned.",
    )
}

android {
    namespace = "com.emaki.app"

    defaultConfig {
        applicationId = "com.emaki.app"
        versionCode = emakiVersionCode
        versionName = emakiVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (releaseSigning != null && releaseSigningFile != null) {
            create("release") {
                storeFile = releaseSigningFile
                storePassword = releaseSigning.getValue("storePassword")
                keyAlias = releaseSigning.getValue("keyAlias")
                keyPassword = releaseSigning.getValue("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (releaseSigning != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        // Profile generation requires an unobfuscated build (BaselineProfileRule); it is a
        // release-shaped variant signed with the debug key and never shipped.
        create("benchmark") {
            initWith(getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.minHeapSize = "64m"
            it.maxHeapSize = "512m"
            it.systemProperty("user.timezone", "Asia/Shanghai")
        }
    }
}

dependencies {
    implementation(project(":feature:gallery"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:account"))
    implementation(project(":feature:library"))
    implementation(project(":feature:reader"))
    implementation(project(":feature:downloads"))
    implementation(project(":feature:settings"))
    implementation(project(":download"))
    implementation(project(":data"))
    implementation(project(":domain"))
    implementation(project(":core:designsystem"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.adaptive)
    implementation(libs.androidx.adaptive.layout)
    implementation(libs.androidx.adaptive.navigation)
    implementation(libs.androidx.adaptive.navigation.suite)
    implementation(libs.androidx.window.size)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.serialization.json)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(project(":core:testing"))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.hilt.android.testing)
    testImplementation(libs.konsist)
    kspTest(libs.hilt.compiler)

    androidTestImplementation(project(":core:testing")) {
        // Robolectric/Roborazzi are JVM-only and must not ship in the on-device test APK.
        exclude(group = "org.robolectric")
        exclude(group = "io.github.takahirom.roborazzi")
    }
    androidTestImplementation(project(":core:database"))
    androidTestImplementation(libs.androidx.room.runtime)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
