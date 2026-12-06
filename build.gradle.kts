plugins {
    alias(libs.plugins.android.app) apply false
    alias(libs.plugins.android.lib) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
    id("io.gitlab.arturbosch.detekt") version "1.23.8"
    id("org.sonarqube") version "7.2.3.7755"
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
        property("sonar.exclusions", "**/build/**")
    }
}
