plugins {
    id("emaki.android.library")
    id("emaki.android.compose")
}

android {
    namespace = "com.emaki.core.designsystem"
}

dependencies {
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    testImplementation(project(":core:testing"))
    testImplementation(libs.kotlinx.serialization.json)
}
