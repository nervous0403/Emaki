plugins {
    id("emaki.jvm.library")
}

dependencies {
    implementation(libs.jsoup)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
}

tasks.register<JavaExec>("liveSiteInspect") {
    group = "verification"
    description = "Live-site parser inspection (real pages; configure via -PemakiInspect* properties)."
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.emaki.core.parser.LiveSiteInspectionKt")
    workingDir = rootProject.projectDir
    jvmArgs("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8")
    listOf(
        "emakiInspectBaseUrl" to "emaki.inspect.baseUrl",
        "emakiInspectProxy" to "emaki.inspect.proxy",
        "emakiInspectCookieFile" to "emaki.inspect.cookieFile",
        "emakiInspectCookie" to "emaki.inspect.cookie",
        "emakiInspectGid" to "emaki.inspect.gid",
        "emakiInspectToken" to "emaki.inspect.token",
    ).forEach { (prop, sys) ->
        providers.gradleProperty(prop).orNull?.let { systemProperty(sys, it) }
    }
}
