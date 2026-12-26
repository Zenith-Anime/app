import dev.detekt.gradle.Detekt
import dev.detekt.gradle.extensions.FailOnSeverity
import org.gradle.api.artifacts.VersionCatalogsExtension

plugins {
    id("dev.detekt")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
val isFormatTaskRequested = gradle.startParameter.taskNames.any { it.endsWith("detektFormat") }
val isAutoCorrectEnabled =
    providers
        .gradleProperty("detektAutoCorrect")
        .map(String::toBoolean)
        .orElse(isFormatTaskRequested)

detekt {
    buildUponDefaultConfig.set(true)
    allRules.set(true)
    parallel.set(true)
    config.setFrom(rootProject.files("config/detekt/detekt.yml"))
    autoCorrect.set(isAutoCorrectEnabled)
}

dependencies {
    detektPlugins(libs.findLibrary("detekt-rules-ktlint").get())
    detektPlugins(libs.findLibrary("detekt-compose-rules").get())
}

tasks.withType<Detekt>().configureEach {
    jvmTarget.set("17")
    failOnSeverity.set(FailOnSeverity.Warning)
    reports {
        checkstyle.required.set(false)
        html.required.set(false)
        sarif.required.set(true)
        markdown.required.set(false)
    }
    exclude("**/build/**", "**/generated/**")
    exclude(ExcludeGeneratedSourcesSpec())
}

// Serialize autoCorrect writes on shared KMP commonMain/commonTest sources.
tasks.matching { it.name == "detektMainAndroid" }.configureEach {
    mustRunAfter("detektMainJvm")
}
tasks.matching { it.name == "detektHostTestAndroid" }.configureEach {
    mustRunAfter("detektTestJvm")
}
