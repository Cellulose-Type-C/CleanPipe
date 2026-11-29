/*
 * SPDX-FileCopyrightText: 2026 CleanPipe contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

// The new channel page: banner, subscribe controls and the channel's videos, shorts, live streams,
// playlists and about text. Like the other new screens, it must not depend on :app; the app plugs
// its extractor, subscriptions and navigation in through ChannelHost.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.jetbrains.kotlin.multiplatform)
    alias(libs.plugins.jetbrains.kotlin.compose)
    alias(libs.plugins.jetbrains.compose.multiplatform)
}

kotlin {
    jvmToolchain(21)

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.foundation.ExperimentalFoundationApi"
        )
    }

    android {
        namespace = "org.cleanpipe.channel"
        compileSdk {
            version = release(NEWPIPE_VERSION_SDK_COMPILE_MAJOR) {
                minorApiLevel = NEWPIPE_VERSION_SDK_COMPILE_MINOR
            }
        }
        minSdk {
            version = release(NEWPIPE_VERSION_SDK_MIN)
        }
        androidResources {
            enable = true
        }
    }

    jvm()

    sourceSets {
        commonMain.dependencies {
            api(projects.ui)
            api(libs.newpipe.extractor)

            implementation(libs.jetbrains.compose.runtime)
            implementation(libs.jetbrains.compose.foundation)
            implementation(libs.jetbrains.compose.material3)
            implementation(libs.jetbrains.compose.ui)
            implementation(libs.jetbrains.compose.resources)
            implementation(libs.jetbrains.lifecycle.runtime.compose)
            implementation(libs.jetbrains.lifecycle.viewmodel)
            implementation(libs.coil.compose)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity)
            implementation(libs.androidx.appcompat)
            implementation(libs.androidx.core)
            implementation(libs.androidx.fragment)
            implementation(libs.kotlinx.coroutines.android)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "org.cleanpipe.channel.resources"
}
