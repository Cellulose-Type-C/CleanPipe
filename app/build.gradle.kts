/*
 * SPDX-FileCopyrightText: 2025 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

import com.android.build.api.dsl.ApplicationExtension
import java.util.Properties
import java.util.regex.Pattern

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.ksp)
    alias(libs.plugins.jetbrains.kotlin.compose)
    alias(libs.plugins.jetbrains.kotlin.parcelize)
    alias(libs.plugins.jetbrains.kotlinx.serialization)
    alias(libs.plugins.sonarqube)
    alias(libs.plugins.about.libraries)
    checkstyle
}

val gitWorkingBranch = providers.exec {
    commandLine("git", "branch", "--show-current")
}.standardOutput.asText.map { it.trim() }
val defaultBranches = listOf("master", "dev")
val workingBranch = gitWorkingBranch.getOrElse("")
val normalizedWorkingBranch = workingBranch
    .replaceFirst("^[^A-Za-z]+".toRegex(), "")
    .replace("[^0-9A-Za-z]+".toRegex(), "")

kotlin {
    jvmToolchain(21)
}

// Where the YouTube remote config is published, see YoutubeRemoteConfigUpdater. Nothing is
// downloaded without it. It can be set with `youtube.remote.config.url` in local.properties or
// as a Gradle property.
val youtubeRemoteConfigUrl: String = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}.getProperty("youtube.remote.config.url")
    ?: providers.gradleProperty("youtube.remote.config.url").orNull
    ?: ""

// Optional default Live Jam WebSocket server URL (for example https://jam.yourdomain.com).
// Set via `jam.server.url` in local.properties, `-Pjam.server.url=...`, or the `JAM_SERVER_URL`
// CI secret env var. Users can also enter or override their server URL inside Play Mode → JAM.
val jamServerUrl: String = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}.getProperty("jam.server.url")?.takeIf { it.isNotBlank() }
    ?: providers.gradleProperty("jam.server.url").orNull?.takeIf { it.isNotBlank() }
    ?: System.getenv("JAM_SERVER_URL")?.takeIf { it.isNotBlank() }
    ?: ""

// Release signing is opt-in via the environment (CI secrets) or Gradle properties
// signing.storeFile / signing.storePassword / signing.keyAlias / signing.keyPassword.
// The keystore and its passwords are never committed; without them the release build
// stays unsigned (local development), and the release workflow says so loudly.
fun signingSetting(name: String): String? =
    System.getenv("SIGNING_$name")?.takeIf { it.isNotBlank() }
        ?: providers.gradleProperty("signing.$name").orNull?.takeIf { it.isNotBlank() }

val releaseStoreFile = signingSetting("STORE_FILE")
val releaseStorePassword = signingSetting("STORE_PASSWORD")
val releaseKeyAlias = signingSetting("KEY_ALIAS")
val releaseKeyPassword = signingSetting("KEY_PASSWORD")
val hasReleaseSigning = !releaseStoreFile.isNullOrBlank() &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()
if (!hasReleaseSigning &&
    (releaseStoreFile != null || releaseStorePassword != null || releaseKeyAlias != null || releaseKeyPassword != null)
) {
    logger.warn(
        "Partial release signing configuration: release builds will be UNSIGNED. " +
            "Set SIGNING_STORE_FILE, SIGNING_STORE_PASSWORD, SIGNING_KEY_ALIAS and SIGNING_KEY_PASSWORD."
    )
}

configure<ApplicationExtension> {
    compileSdk {
        version = release(NEWPIPE_VERSION_SDK_COMPILE_MAJOR) {
            minorApiLevel = NEWPIPE_VERSION_SDK_COMPILE_MINOR
        }
    }
    namespace = CLEANPIPE_APPLICATION_ID

    defaultConfig {
        applicationId = CLEANPIPE_APPLICATION_ID
        resValue("string", "app_name", "CleanPipe")
        minSdk {
            version = release(NEWPIPE_VERSION_SDK_MIN)
        }
        targetSdk {
            version = release(NEWPIPE_VERSION_SDK_TARGET)
        }

        versionCode = System.getProperty("versionCodeOverride")?.toInt() ?: NEWPIPE_VERSION_CODE

        versionName = NEWPIPE_VERSION_NAME
        buildConfigField(
            "String",
            "YOUTUBE_REMOTE_CONFIG_URL",
            "\"${youtubeRemoteConfigUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\""
        )
        buildConfigField(
            "String",
            "JAM_SERVER_URL",
            "\"${jamServerUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\""
        )
        System.getProperty("versionNameSuffix")?.let { versionNameSuffix = it }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            isDebuggable = true

            // suffix the app id with git branch name, so that the builds of other branches are
            // other apps. The name stays the same: it is what the launcher shows
            resValue("string", "app_name", "CleanPipe Debug")
            applicationIdSuffix = if (normalizedWorkingBranch.isEmpty() || workingBranch in defaultBranches) {
                ".debug"
            } else {
                ".debug.$normalizedWorkingBranch"
            }
        }

        if (hasReleaseSigning) {
            signingConfigs {
                create("release") {
                    storeFile = file(releaseStoreFile!!)
                    storePassword = releaseStorePassword
                    keyAlias = releaseKeyAlias
                    keyPassword = releaseKeyPassword
                }
            }
        }

        release {
            System.getProperty("packageSuffix")?.let { suffix ->
                applicationIdSuffix = suffix
                resValue("string", "app_name", "CleanPipe $suffix")
            }
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }

        register("continuous") {
            initWith(getByName("release"))
            // library modules (:videopage, :search) only define debug and release
            matchingFallbacks += "release"
            signingConfig = signingConfigs.getByName("debug")
            // Not the default build type: a debug-signed, release-rules variant must
            // never be what a bare `./gradlew assemble` produces by accident.

            // suffix the app id with git branch name, as for the debug builds
            resValue("string", "app_name", "CleanPipe Continuous")
            applicationIdSuffix = if (normalizedWorkingBranch.isEmpty() || workingBranch in defaultBranches) {
                ".continuous"
            } else {
                ".continuous.$normalizedWorkingBranch"
            }
        }
    }

    lint {
        lintConfig = file("lint.xml")
        // Continue the debug build even when errors are found
        abortOnError = false
    }

    compileOptions {
        // Flag to enable support for the new language APIs
        isCoreLibraryDesugaringEnabled = true
        encoding = "utf-8"
    }

    sourceSets {
        getByName("androidTest") {
            assets.directories += "$projectDir/schemas"
        }
    }

    androidResources {
        generateLocaleConfig = true
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        resValues = true
    }

    packaging {
        resources {
            // remove two files which belong to jsoup
            // no idea how they ended up in the META-INF dir...
            excludes += setOf(
                "META-INF/README.md",
                "META-INF/CHANGES",
                "META-INF/COPYRIGHT" // "COPYRIGHT" belongs to RxJava...
            )
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// QuickJS is a native library, which is the one of the desktop when the unit tests run on it
configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") }.configureEach {
    resolutionStrategy.dependencySubstitution {
        substitute(module("io.github.dokar3:quickjs-kt-android"))
            .using(module("io.github.dokar3:quickjs-kt-jvm:${libs.versions.quickjs.kt.get()}"))
    }
}

// Custom dependency configuration for ktlint
val ktlint by configurations.creating

checkstyle {
    configDirectory = rootProject.file("checkstyle")
    isIgnoreFailures = false
    isShowViolations = true
    toolVersion = libs.versions.checkstyle.get()
}

tasks.register<Checkstyle>("runCheckstyle") {
    source("src")
    include("**/*.java")
    exclude("**/gen/**")
    exclude("**/R.java")
    exclude("**/BuildConfig.java")
    exclude("main/java/us/shandian/giga/**")

    classpath = configurations.getByName("checkstyle")

    isShowViolations = true

    reports {
        xml.required = true
        html.required = true
    }
}

val outputDir = project.layout.buildDirectory.dir("reports/ktlint/")
val inputFiles = fileTree("src") { include("**/*.kt") }

tasks.register<JavaExec>("runKtlint") {
    inputs.files(inputFiles)
    outputs.dir(outputDir)
    mainClass.set("com.pinterest.ktlint.Main")
    classpath = configurations.getByName("ktlint")
    args = listOf("--editorconfig=../.editorconfig", "src/**/*.kt")
    jvmArgs = listOf("--add-opens", "java.base/java.lang=ALL-UNNAMED")
}

tasks.register<JavaExec>("formatKtlint") {
    inputs.files(inputFiles)
    outputs.dir(outputDir)
    mainClass.set("com.pinterest.ktlint.Main")
    classpath = configurations.getByName("ktlint")
    args = listOf("--editorconfig=../.editorconfig", "-F", "src/**/*.kt")
    jvmArgs = listOf("--add-opens", "java.base/java.lang=ALL-UNNAMED")
}

tasks.register<CheckDependenciesOrder>("checkDependenciesOrder") {
    tomlFile = layout.projectDirectory.file("../gradle/libs.versions.toml")
}

afterEvaluate {
    tasks.named("preDebugBuild").configure {
        if (!System.getProperties().containsKey("skipFormatKtlint")) {
            dependsOn("formatKtlint")
        }
        dependsOn("runCheckstyle", "runKtlint", "checkDependenciesOrder")
    }
}

sonar {
    properties {
        property("sonar.projectKey", "TeamNewPipe_NewPipe")
        property("sonar.organization", "teamnewpipe")
        property("sonar.host.url", "https://sonarcloud.io")
    }
}

dependencies {
    // Desugaring
    coreLibraryDesugaring(libs.android.desugar)

    // NewPipe libraries
    implementation(projects.shared)
    implementation(projects.videopage)
    implementation(projects.search)
    implementation(projects.ui)
    implementation(projects.home)
    implementation(projects.library)
    implementation(projects.subscriptions)
    implementation(projects.upnext)
    implementation(projects.channel)
    implementation(libs.newpipe.nanojson)
    implementation(libs.newpipe.extractor)

    // Checkstyle
    checkstyle(libs.puppycrawl.checkstyle)
    ktlint(libs.pinterest.ktlint)

    // AndroidX
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.cardview)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.androidx.preference)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime)
    implementation(libs.google.android.material)
    implementation(libs.androidx.webkit)

    // Compose
    implementation(libs.jetbrains.compose.material3)

    // Kotlinx Serialization
    implementation(libs.kotlinx.serialization.json)

    // JavaScript, to solve the challenges which YouTube hides in its player
    implementation(libs.quickjs.kt)

    // Third-party libraries

    // HTML parser
    implementation(libs.jsoup)

    // HTTP client
    implementation(libs.squareup.okhttp)
    implementation(libs.squareup.okhttp.brotli)

    // Image loading
    implementation(libs.coil.compose)
    implementation(libs.squareup.okio)
    implementation(libs.coil.network.okhttp)

    // Properly restarting
    implementation(libs.jakewharton.phoenix)

    // Reactive extensions for Java VM
    // RxJava binding APIs for Android UI widgets

    // Date and time formatting
    implementation(libs.ocpsoft.prettytime)

    // Debugging and memory leak detection
    debugImplementation(libs.squareup.leakcanary.watcher)
    debugImplementation(libs.squareup.leakcanary.plumber)
    debugImplementation(libs.squareup.leakcanary.core)
    // Debug bridge for Android

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.mockito.core)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.runner)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.assertj.core)
}

aboutLibraries {
    collect {
        configPath = file("../config/aboutlibraries")
    }
    export {
        outputFile = file("../shared/src/androidMain/assets/aboutlibraries.json")
        prettyPrint = true
        excludeFields.addAll("organization", "scm", "funding")
    }
    library {
        exclusionPatterns = listOf(
            Pattern.compile("^com\\.github\\.TeamNewPipe:NewPipeExtractor$"),
        )
    }
}
