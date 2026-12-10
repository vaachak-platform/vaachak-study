import org.gradle.testing.jacoco.tasks.JacocoReport
plugins {
    alias(libs.plugins.android.lib)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    jacoco
}
android {
    namespace = "org.vaachak.study.core"

    compileSdk = libs.versions.compileSdk.get().toInt()
    testCoverage { jacocoVersion = libs.versions.jacoco.get() }
    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    }
    buildTypes {
        debug {
            enableUnitTestCoverage = true
            enableAndroidTestCoverage = true

        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
    lint { abortOnError = true; warningsAsErrors = false }
}
room { schemaDirectory("$projectDir/schemas") }
dependencies {
    coreLibraryDesugaring(libs.desugar)
    implementation(libs.androidx.core)
    implementation(libs.readium.shared)
    implementation(libs.readium.streamer)
    implementation(libs.jsoup)
    constraints { implementation(libs.jsoup) { version { strictly(libs.versions.jsoup.get()) } } }
    api(libs.coroutines)
    api(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.datastore)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.coroutines.test)
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
jacoco { toolVersion = libs.versions.jacoco.get() }
tasks.register<JacocoReport>("jacocoDebugUnitTestReport") {
    dependsOn("testDebugUnitTest")
    reports { xml.required.set(true); html.required.set(true) }
    val filters = listOf("**/R.class", "**/R$*.class", "**/BuildConfig.*", "**/*_Factory*.*",
        "**/*_Impl*.*", "**/*_GeneratedInjector*.*", "**/Hilt_*.*", "**/*_HiltModules*.*",
        "**/*MembersInjector*.*", "**/*_Provide*Factory*.*", "**/*ComposableSingletons*.*")
    classDirectories.setFrom(files(
        fileTree(layout.buildDirectory.dir("tmp/kotlin-classes/debug")) { exclude(filters) },
        fileTree(layout.buildDirectory.dir("intermediates/javac/debug/compileDebugJavaWithJavac/classes")) { exclude(filters) }
    ))
    sourceDirectories.setFrom(files("src/main/kotlin"))
    executionData.setFrom(fileTree(layout.buildDirectory) {
        include("outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec", "jacoco/testDebugUnitTest.exec")
    })
}
