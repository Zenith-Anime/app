plugins {
    id("zenith.kmp.domain")
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

abstract class GenerateAppBuildInfoTask : DefaultTask() {
    @get:Input
    abstract val appVersionName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val outFile = outputDir.file("com/ineedmypills/zenith/domain/model/AppBuildInfo.kt").get().asFile
        outFile.parentFile.mkdirs()
        outFile.writeText(
            """
            package com.ineedmypills.zenith.domain.model

            public object AppBuildInfo {
                public const val VERSION_NAME: String = "${appVersionName.get()}"
                public const val GITHUB_ISSUES_URL: String = "https://github.com/Zenith-Anime/app/issues/new"
            }
            """.trimIndent() + "\n",
        )
    }
}

val generateAppBuildInfo =
    tasks.register<GenerateAppBuildInfoTask>("generateAppBuildInfo") {
        appVersionName.set(providers.gradleProperty("app.versionName"))
        outputDir.set(layout.buildDirectory.dir("generated/appBuildInfo/commonMain/kotlin"))
    }

kotlin {
    sourceSets {
        commonMain {
            kotlin.srcDir(generateAppBuildInfo.flatMap { it.outputDir })
            dependencies {
                api(project(path = ":core:provider-contract"))
                api(libs.kotlinx.collections.immutable)
                implementation(libs.kotlin.inject.runtime)
                api(libs.kermit)
                api(libs.arrow.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.coroutines.core)
            }
        }
        commonTest {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.turbine)
            }
        }
    }
}

dependencies {
    add("kspCommonMainMetadata", libs.kotlin.inject.compiler)
    add("kspJvm", libs.kotlin.inject.compiler)
}
