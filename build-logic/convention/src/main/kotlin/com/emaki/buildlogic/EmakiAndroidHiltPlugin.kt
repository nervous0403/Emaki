package com.emaki.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project

class EmakiAndroidHiltPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("emaki.android.ksp")
            pluginManager.apply("com.google.dagger.hilt.android")

            val handler = dependencies
            handler.add("implementation", library("hilt-android").get())
            handler.add("ksp", library("hilt-compiler").get())
        }
    }
}
