plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.kover)
    alias(libs.plugins.binary.compatibility.validator)
    alias(libs.plugins.dependency.analysis)
    alias(libs.plugins.dokka)
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.nucleus) apply false
    alias(libs.plugins.androidx.room) apply false
}

kover {
    reports {
        filters {
            excludes {
                classes(
                    "*_Factory*",
                    "*ComponentInject*",
                    "*_Impl*",
                    "*.BuildConfig",
                    "*.ui.*",
                    "*.di.*",
                    "*.MainActivity*",
                    "*.App",
                    "*.ZenithApp",
                )
            }
        }
        verify {
            rule {
                bound {
                    minValue = 80
                    coverageUnits = kotlinx.kover.gradle.plugin.dsl.CoverageUnit.INSTRUCTION
                }
                bound {
                    minValue = 80
                    coverageUnits = kotlinx.kover.gradle.plugin.dsl.CoverageUnit.BRANCH
                }
            }
        }
    }
}

dependencyAnalysis {
    issues {
        all {
            onAny {
                severity("fail")
            }
        }
    }
}

dokka {
    dokkaPublications.html {
        failOnWarning.set(true)
    }
}

subprojects {
    apply(plugin = "org.jetbrains.kotlinx.kover")

    plugins.withId("com.android.library") {
        dependencies {
            add("lintChecks", libs.slack.compose.lints)
        }
        configure<com.android.build.api.dsl.LibraryExtension> {
            lint {
                abortOnError = true
                warningsAsErrors = true
            }
        }
    }

    plugins.withId("com.android.application") {
        dependencies {
            add("lintChecks", rootProject.libs.slack.compose.lints)
        }
        configure<com.android.build.api.dsl.ApplicationExtension> {
            lint {
                abortOnError = true
                warningsAsErrors = true
            }
        }
    }

    plugins.withType<org.jetbrains.kotlin.gradle.plugin.KotlinBasePluginWrapper>().configureEach {
        configure<org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension> {
            explicitApiWarning()
        }
    }

    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
        compilerOptions {
            allWarningsAsErrors.set(true)
            progressiveMode.set(true)
        }
    }

    tasks.withType<Test>().configureEach {
        useJUnit()
        systemProperty("user.language", "en")
        systemProperty("user.country", "US")
        reports {
            junitXml.required.set(true)
        }
        testLogging {
            events("passed", "skipped", "failed")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            showStandardStreams = false
        }
    }
}

val fullDetektTaskNames =
    setOf(
        "detektDebug",
        "detektRelease",
        "detektDebugUnitTest",
        "detektDebugAndroidTest",
        "detektMain",
        "detektTest",
        "detektMainJvm",
        "detektTestJvm",
        "detektMainAndroid",
        "detektHostTestAndroid",
    )

fun Project.detektFullTasks(): List<TaskCollection<Task>> =
    listOf(tasks.matching { it.name in fullDetektTaskNames })

val detektFull =
    tasks.register("detektFull") {
        group = "verification"
        description = "Runs type-resolved Detekt 2.0 analysis on all subprojects"
        dependsOn(subprojects.flatMap { it.detektFullTasks() })
    }

tasks.register("detektFormat") {
    group = "formatting"
    description = "Auto-formats Kotlin code via Detekt 2.0 ktlint wrapper"
    dependsOn(subprojects.flatMap { it.detektFullTasks() })
}

tasks.register("detektAll") {
    group = "verification"
    description = "Alias for detektFull (type-resolved Detekt 2.0 analysis)"
    dependsOn(detektFull)
}

val verifyNoNewSuppressions =
    tasks.register<Exec>("verifyNoNewSuppressions") {
        group = "verification"
        description = "Fails if git diff adds @Suppress / @file:Suppress / @SuppressWarnings without approval marker"
        commandLine("bash", "scripts/check-no-suppress.sh")
    }

tasks.register("checkArchitecture") {
    group = "verification"
    description = "Aggregated architecture and static analysis verification task"
    dependsOn(
        detektFull,
        verifyNoNewSuppressions,
        ":app:testDebugUnitTest",
        "buildHealth",
    )
}

tasks.matching { it.name == "check" }.configureEach {
    dependsOn("checkArchitecture")
}
