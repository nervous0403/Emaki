package com.emaki.app.architecture

internal data class SourceFileInfo(
    val packageName: String,
    val imports: List<String>,
    val text: String = "",
)

internal object ArchitectureRules {
    private val featureForbiddenRoots = listOf(
        "com.emaki.data",
        "com.emaki.core.network",
        "com.emaki.core.database",
        "com.emaki.core.preferences",
    )

    fun featureViolations(file: SourceFileInfo): List<String> {
        if (!file.packageName.isIn("com.emaki.feature")) return emptyList()
        val ownFeature = file.packageName
            .substringAfter("com.emaki.feature.", missingDelimiterValue = "")
            .substringBefore('.')
        return file.imports.filter { importName ->
            featureForbiddenRoots.any { importName.isIn(it) } ||
                (importName.isIn("com.emaki.feature") && importName.featureName() != ownFeature)
        }
    }

    fun domainViolations(file: SourceFileInfo): List<String> {
        if (!file.packageName.isIn("com.emaki.domain")) return emptyList()
        val forbiddenRoots = listOf(
            "android",
            "androidx",
            "com.emaki.data",
            "com.emaki.feature",
            "com.emaki.download",
            "com.emaki.app",
        )
        return file.imports.filter { importName ->
            forbiddenRoots.any { importName.isIn(it) } ||
                (importName.isIn("com.emaki.core") && !importName.isIn("com.emaki.core.common"))
        }
    }

    fun downloadTransitionViolations(file: SourceFileInfo): Boolean {
        if (file.text.isEmpty()) return false
        val touchesQueueEvents = file.text.contains("DownloadTaskEvent") ||
            file.text.contains("DownloadPageEvent")
        if (!touchesQueueEvents) return false
        return !file.packageName.isIn("com.emaki.domain.download") &&
            !file.packageName.isIn("com.emaki.data") &&
            !file.packageName.isIn("com.emaki.download") &&
            !file.packageName.isIn("com.emaki.core.testing")
    }

    fun dataViolations(file: SourceFileInfo): List<String> {
        if (!file.packageName.isIn("com.emaki.data")) return emptyList()
        return file.imports.filter {
            it.isIn("com.emaki.feature") || it.isIn("com.emaki.app")
        }
    }

    private fun String.featureName(): String =
        substringAfter("com.emaki.feature.", missingDelimiterValue = "").substringBefore('.')

    fun String.isIn(root: String): Boolean = this == root || startsWith("$root.")
}
