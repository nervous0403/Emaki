plugins {
    id("emaki.android.library")
    id("emaki.android.hilt")
}

android {
    namespace = "com.emaki.download"

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":core:common"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(project(":core:preferences"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(project(":core:testing"))
    testImplementation(project(":data"))
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.androidx.work.testing)
}
