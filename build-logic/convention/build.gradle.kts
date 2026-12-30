import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "emaki.android.application"
            implementationClass = "com.emaki.buildlogic.EmakiAndroidApplicationPlugin"
        }
        register("androidLibrary") {
            id = "emaki.android.library"
            implementationClass = "com.emaki.buildlogic.EmakiAndroidLibraryPlugin"
        }
        register("androidFeature") {
            id = "emaki.android.feature"
            implementationClass = "com.emaki.buildlogic.EmakiAndroidFeaturePlugin"
        }
        register("androidCompose") {
            id = "emaki.android.compose"
            implementationClass = "com.emaki.buildlogic.EmakiAndroidComposePlugin"
        }
        register("androidHilt") {
            id = "emaki.android.hilt"
            implementationClass = "com.emaki.buildlogic.EmakiAndroidHiltPlugin"
        }
        register("androidKsp") {
            id = "emaki.android.ksp"
            implementationClass = "com.emaki.buildlogic.EmakiAndroidKspPlugin"
        }
        register("jvmLibrary") {
            id = "emaki.jvm.library"
            implementationClass = "com.emaki.buildlogic.EmakiJvmLibraryPlugin"
        }
    }
}

dependencies {
    compileOnly(libs.agp.gradle)
    compileOnly(libs.kotlin.gradle)
    compileOnly(libs.ksp.gradle)
    compileOnly(libs.hilt.gradle)
}
