plugins {
    id("emaki.android.library")
}

android {
    namespace = "com.emaki.core.preferences"
}

dependencies {
    implementation(project(":core:common"))
    api(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(project(":core:testing"))
}
