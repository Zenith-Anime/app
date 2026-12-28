import java.io.StringReader
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    kotlin("plugin.parcelize")
    id("zenith.detekt")
}

android {
    namespace = "com.ineedmypills.zenith"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    ndkVersion = "30.0.16248370"

    androidResources {
        localeFilters += listOf("ru", "en")
    }

    defaultConfig {
        applicationId = "com.ineedmypills.zenith"
        minSdk = 26
        targetSdk = 37
        versionCode = providers.gradleProperty("app.versionCode").get().toInt()
        versionName = providers.gradleProperty("app.versionName").get()

        val localProps =
            providers
                .fileContents(rootProject.layout.projectDirectory.file("local.properties"))
                .asText
                .map { content -> Properties().apply { load(StringReader(content)) } }
                .orElse(Properties())
        val androidGoogleClientId =
            providers
                .environmentVariable("GOOGLE_DRIVE_ANDROID_CLIENT_ID")
                .orElse(providers.gradleProperty("GOOGLE_DRIVE_ANDROID_CLIENT_ID"))
                .orElse(localProps.map { it.getProperty("GOOGLE_DRIVE_ANDROID_CLIENT_ID") ?: "" })
                .get()
                .trim()
        manifestPlaceholders["googleOAuthRedirectScheme"] =
            if (androidGoogleClientId.isNotBlank()) {
                androidGoogleClientId.split('.').reversed().joinToString(".")
            } else {
                "zenith.google.oauth.unconfigured"
            }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testOptions {
            unitTests.isReturnDefaultValues = true
            unitTests.isIncludeAndroidResources = true
        }
    }

    val releaseKeystorePath = System.getenv("KEYSTORE_PATH") ?: "keystore.jks"
    val releaseKeystoreFile = file(releaseKeystorePath)
    val releaseKeystorePassword = System.getenv("KEYSTORE_PASSWORD")
    val releaseKeyAlias = System.getenv("KEY_ALIAS")
    val releaseKeyPassword = System.getenv("KEY_PASSWORD")
    val hasReleaseSigning =
        releaseKeystoreFile.exists() &&
            !releaseKeystorePassword.isNullOrBlank() &&
            !releaseKeyAlias.isNullOrBlank() &&
            !releaseKeyPassword.isNullOrBlank()

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = releaseKeystoreFile
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }

    val disableAbiSplits =
        providers.gradleProperty("disableAbiSplits").orNull == "true" ||
            gradle.startParameter.taskNames.any { it.contains("bundle", ignoreCase = true) }

    splits {
        abi {
            isEnable = !disableAbiSplits
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
            isUniversalApk = false
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
        disable += listOf(
            "AndroidGradlePluginVersion",
            "GradleDependency",
            "NewerVersionAvailable",
            "AppLinkUrlError",
            "UnusedResources",
        )
    }
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(path = ":core:domain"))
    implementation(project(path = ":core:data"))
    implementation(project(path = ":core:ui"))
    implementation(project(path = ":core:di"))
    implementation(project(path = ":core:provider-contract"))
    implementation(project(path = ":feature:onboarding"))
    implementation(project(path = ":feature:home"))
    implementation(project(path = ":feature:bookmarks"))
    implementation(project(path = ":feature:search"))
    implementation(project(path = ":feature:details"))
    implementation(project(path = ":feature:settings"))
    implementation(project(path = ":feature:player"))
    implementation(project(path = ":navigation"))


    implementation(libs.decompose)
    implementation(libs.decompose.compose)
    implementation(libs.decompose.compose.experimental)
    implementation(libs.mvikotlin)
    implementation(libs.mvikotlin.main)
    implementation(libs.mvikotlin.extensions.coroutines)
    debugImplementation(libs.mvikotlin.logging)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)

    // kotlin-inject
    implementation(libs.kotlin.inject.runtime)
    ksp(libs.kotlin.inject.compiler)
    implementation(libs.kermit)

    // Ktor
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.ktor.client.logging)
    implementation(libs.ktor.client.auth)
    implementation(libs.ktor.client.encoding)

    // Serialization
    implementation(libs.kotlinx.serialization.json)

    // Image loading
    implementation(libs.coil.compose)
    implementation(libs.coil.network.ktor3)

    // Haze
    implementation(libs.haze)
    implementation(libs.haze.blur)

    // Room KMP
    implementation(libs.androidx.room.runtime)

    // Torrent
    implementation(libs.jlibtorrent)
    implementation(libs.jlibtorrent.android.arm)
    implementation(libs.jlibtorrent.android.arm64)
    implementation(libs.jlibtorrent.android.x86)
    implementation(libs.jlibtorrent.android.x64)

    // Scraper
    implementation(libs.quickjs.kt)
    implementation(libs.quickjs.kt.converter.ktxserialization)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.konsist)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}