plugins {
    id("emaki.android.library")
    id("emaki.android.hilt")
}

android {
    namespace = "com.emaki.data"

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":core:common"))
    implementation(project(":core:network"))
    implementation(project(":core:parser"))
    implementation(project(":core:database"))
    implementation(project(":core:preferences"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.core.ktx)
    // EmakiDatabase / CookieStore are assembled by the Hilt DataModule here.
    implementation(libs.androidx.room.runtime)
    implementation(libs.okhttp)

    testImplementation(project(":core:testing"))
    testImplementation(libs.androidx.room.runtime)
}
