package com.emaki.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project

class EmakiAndroidFeaturePlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("emaki.android.library")
            pluginManager.apply("emaki.android.compose")
            pluginManager.apply("emaki.android.hilt")
        }
    }
}
