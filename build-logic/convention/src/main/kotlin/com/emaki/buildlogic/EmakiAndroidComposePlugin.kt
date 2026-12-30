package com.emaki.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.findByType

class EmakiAndroidComposePlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.plugin.compose")

            extensions.findByType<ApplicationExtension>()?.buildFeatures?.compose = true
            extensions.findByType<LibraryExtension>()?.buildFeatures?.compose = true

            val handler = dependencies
            handler.add("implementation", handler.platform(library("androidx-compose-bom").get()))
            handler.add("implementation", library("androidx-compose-ui").get())
            handler.add("implementation", library("androidx-compose-ui-graphics").get())
            handler.add("implementation", library("androidx-compose-foundation").get())
            handler.add("implementation", library("androidx-compose-animation").get())
            handler.add("implementation", library("androidx-compose-material3").get())
            handler.add("implementation", library("androidx-compose-ui-tooling-preview").get())
            handler.add("debugImplementation", library("androidx-compose-ui-tooling").get())
        }
    }
}
