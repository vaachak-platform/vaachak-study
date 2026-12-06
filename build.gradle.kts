plugins {
    alias(libs.plugins.android.app) apply false
    alias(libs.plugins.android.lib) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
    id("io.gitlab.arturbosch.detekt") version "1.23.8"
    id("org.sonarqube") version "7.6.0.18749"
}
version = libs.versions.appVersion.get()
detekt {
    buildUponDefaultConfig = true
    config.setFrom(files("config/detekt/detekt.yml"))
    source.setFrom(files("core/src/main/kotlin", "study/src/main/kotlin",
        "core/src/test/kotlin", "study/src/test/kotlin",
        "core/src/androidTest/kotlin", "study/src/androidTest/kotlin"))
}
sonar {
    properties {
        property("sonar.projectKey", "vaachak-platform_vaachak-study")
        property("sonar.organization", "vaachak-platform")
        property("sonar.host.url", "https://sonarcloud.io")
        property("sonar.projectVersion", version.toString())
        // Preserve analysis of build and CI infrastructure, but never tests.
        property("sonar.sources", files(".github", "build.gradle.kts", "settings.gradle.kts",
            "core/build.gradle.kts", "study/build.gradle.kts"))
        property("sonar.gradle.scanAll", "false")
    }
}

// Sonar analysis is separate from test execution: Detekt and Gradle test tasks
// above are unchanged. Set scope on every module, not just the root project.
allprojects {
    extensions.configure<org.sonarqube.gradle.SonarExtension>("sonar") {
        properties {
            property("sonar.tests", "")
            property("sonar.test.exclusions", "**/*")
            property("sonar.exclusions", "**/build/**,**/src/test*/**,**/src/androidTest*/**")
            property("sonar.junit.reportPaths", "")
            property("sonar.junit.reportsPath", "")
            property("sonar.surefire.reportsPath", "")
        }
    }
}
subprojects {
    val mainSources = file("src/main")
    val coverageReports = listOf(
        file("build/reports/jacoco/jacocoDebugUnitTestReport/jacocoDebugUnitTestReport.xml"),
        file("build/reports/coverage/androidTest/debug/connected/report.xml")
    )
    extensions.configure<org.sonarqube.gradle.SonarExtension>("sonar") {
        androidVariant = "debug"
        properties {
            property("sonar.sources", mainSources.absolutePath)
            // Only this module's reports: do not set a global -D report list.
            property("sonar.coverage.jacoco.xmlReportPaths", coverageReports)
        }
    }
}
