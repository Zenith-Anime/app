plugins {
    kotlin("multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("zenith.detekt")
}

kotlin {
    explicitApiWarning()

    compilerOptions {
        allWarningsAsErrors.set(true)
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = "com.ineedmypills.zenith." +
            project.path
                .replace(":", ".")
                .replace("-", ".")
                .trimStart('.')
        compileSdk {
            version =
                release(37) {
                    minorApiLevel = 2
                }
        }
        minSdk = 26
        androidResources {
            enable = true
        }
        withHostTest {}
    }

    jvm {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            freeCompilerArgs.add("-Xexpect-actual-classes")
            allWarningsAsErrors.set(true)
        }
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}
