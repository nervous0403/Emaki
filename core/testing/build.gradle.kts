plugins {
    id("emaki.android.library")
}

android {
    namespace = "com.emaki.core.testing"
}

dependencies {
    api(project(":domain"))
    api(libs.junit)
    api(libs.kotlinx.coroutines.test)
    api(libs.turbine)
    api(libs.robolectric)
    api(libs.androidx.test.core.ktx)
    api(libs.okhttp.mockwebserver)
    api(libs.roborazzi)
    api(libs.roborazzi.compose)
    api(libs.roborazzi.junit.rule)
}
