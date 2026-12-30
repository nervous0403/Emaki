pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Emaki"

include(":app")
include(":core:common")
include(":core:designsystem")
include(":core:network")
include(":core:parser")
include(":core:database")
include(":core:preferences")
include(":core:testing")
include(":domain")
include(":data")
include(":download")
include(":feature:gallery")
include(":feature:onboarding")
include(":feature:account")
include(":feature:library")
include(":feature:reader")
include(":feature:downloads")
include(":feature:settings")
include(":benchmark")
