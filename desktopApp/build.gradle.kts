/*
 * SPDX-FileCopyrightText: 2026 CleanPipe contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.jetbrains.kotlin.jvm)
    alias(libs.plugins.jetbrains.kotlin.compose)
    alias(libs.plugins.jetbrains.compose.multiplatform)
    alias(libs.plugins.jetbrains.kotlinx.serialization)
    alias(libs.plugins.about.libraries)
}

kotlin {
    jvmToolchain(21)

    compilerOptions {
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.foundation.ExperimentalFoundationApi"
        )
    }
}

dependencies {
    implementation(projects.shared)
    implementation(projects.ui)
    implementation(projects.home)
    implementation(projects.search)
    implementation(projects.channel)
    implementation(projects.library)
    implementation(projects.subscriptions)
    implementation(projects.upnext)
    implementation(projects.videopage)

    implementation(compose.desktop.currentOs)
    implementation(libs.jetbrains.compose.runtime)
    implementation(libs.jetbrains.compose.foundation)
    implementation(libs.jetbrains.compose.material3)
    implementation(libs.jetbrains.compose.ui)
    implementation(libs.jetbrains.compose.resources)
    implementation(libs.jetbrains.coroutines.swing)
    implementation(libs.jetbrains.compose.preview)
    implementation(libs.jetbrains.lifecycle.viewmodel)
    implementation(libs.jetbrains.lifecycle.runtime.compose)

    implementation(libs.newpipe.extractor)
    implementation(libs.quickjs.kt)
    implementation(libs.squareup.okhttp)
    implementation(libs.squareup.okhttp.brotli)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.sqlite.jdbc)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.vlcj)
    implementation(libs.jsoup)

    testImplementation(kotlin("test"))
}

compose.desktop {
    application {
        mainClass = "org.cleanpipe.desktop.MainKt"
        jvmArgs += listOf("-Xmx768m")

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.AppImage)
            packageName = "CleanPipe"
            packageVersion = NEWPIPE_VERSION_NAME
            description = "CleanPipe Linux Desktop Client"
            modules("java.instrument", "java.net.http", "java.sql", "jdk.unsupported", "jdk.crypto.ec")
            linux {
                packageName = "cleanpipe"
                shortcut = true
                menuGroup = "AudioVideo"
                appCategory = "AudioVideo;Audio;Video;Player"
                debMaintainer = "cleanpipe@localhost"
                iconFile.set(rootProject.file("app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"))
            }
        }
    }
}

aboutLibraries {
    export {
        outputFile = file("../shared/src/jvmMain/resources/aboutlibraries.json")
        prettyPrint = true
        excludeFields.addAll("organization", "scm", "funding")
    }
}
