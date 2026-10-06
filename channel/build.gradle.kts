/*
 * SPDX-FileCopyrightText: 2026 CleanPipe contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

// The new channel page: banner, subscribe controls and the channel's videos, shorts, live streams,
// playlists and about text. Like the other new screens, it must not depend on :app; the app plugs
// its extractor, subscriptions and navigation in through ChannelHost.
plugins {
    alias(libs.plugins.android.module)
    alias(libs.plugins.jetbrains.kotlin.compose)
}

kotlin {
    jvmToolchain(21)
}

android {
    namespace = "org.cleanpipe.channel"
    compileSdk {
        version = release(NEWPIPE_VERSION_SDK_COMPILE_MAJOR) {
            minorApiLevel = NEWPIPE_VERSION_SDK_COMPILE_MINOR
        }
    }
    defaultConfig {
        minSdk {
            version = release(NEWPIPE_VERSION_SDK_MIN)
        }
    }
    buildFeatures {
        compose = true
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }
}

dependencies {
    coreLibraryDesugaring(libs.android.desugar)

    implementation(projects.ui)
    implementation(libs.newpipe.extractor)

    implementation(libs.androidx.appcompat)
    implementation(libs.coil.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.fragment)
    implementation(libs.jetbrains.compose.foundation)
    implementation(libs.jetbrains.compose.material3)
    implementation(libs.jetbrains.compose.runtime)
    implementation(libs.jetbrains.compose.ui)
    implementation(libs.jetbrains.lifecycle.runtime.compose)
    implementation(libs.jetbrains.lifecycle.viewmodel)
    implementation(libs.kotlinx.coroutines.android)
}
