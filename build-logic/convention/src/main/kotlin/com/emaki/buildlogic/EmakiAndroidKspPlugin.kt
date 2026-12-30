package com.emaki.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project

class EmakiAndroidKspPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        target.pluginManager.apply("com.google.devtools.ksp")
    }
}
