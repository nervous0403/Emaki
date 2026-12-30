plugins {
    id("emaki.android.library")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.emaki.core.network"
}

dependencies {
    api(project(":core:common"))
    implementation(libs.okhttp)
    implementation(libs.okhttp.dnsoverhttps)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(project(":core:testing"))
}
