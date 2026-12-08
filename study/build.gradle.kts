import org.gradle.testing.jacoco.tasks.JacocoReport
plugins {
    alias(libs.plugins.android.app)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    jacoco
}
android {
    namespace = "org.vaachak.reader.study"

    compileSdk = libs.versions.compileSdk.get().toInt()
    testCoverage { jacocoVersion = libs.versions.jacoco.get() }
    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        applicationId = "org.vaachak.reader.study"
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = libs.versions.appCode.get().toInt()
        versionName = libs.versions.appVersion.get()
    }
    buildTypes {
        debug {
            enableUnitTestCoverage = true
            enableAndroidTestCoverage = true
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = true; warningsAsErrors = false }

    buildFeatures { compose = true }
    // Verification challenge lives outside the repository, only in an explicitly requested local build.
    val registrationAssets = providers.environmentVariable("STUDY_REGISTRATION_ASSETS").orNull
    if (registrationAssets != null) {
        require(System.getenv("CI") == null) { "Registration assets must never be used in CI" }
        sourceSets.getByName("release").assets.srcDir(registrationAssets)
    }
}
// Hilt 2.57.2's metadata reader predates Kotlin 2.3 metadata. Align the
// build-time processors (including the Hilt plugin's separate javac task)
// with our Kotlin compiler. Do not add metadata to the APK runtime classpath.
// Upstream: https://github.com/google/dagger/issues/5001
val compilerMetadataVersion = libs.versions.kotlin.get()
configurations.configureEach {
    if (name.startsWith("hiltAnnotationProcessor", ignoreCase = true) ||
        name.startsWith("ksp", ignoreCase = true) ||
        name.endsWith("AnnotationProcessorClasspath", ignoreCase = true)
    ) {
        resolutionStrategy.force("org.jetbrains.kotlin:kotlin-metadata-jvm:$compilerMetadataVersion")
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar)
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.hilt)
    ksp(libs.hilt.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.runner)
    androidTestImplementation(libs.androidx.test.core)
    debugImplementation(libs.compose.test.manifest)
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
