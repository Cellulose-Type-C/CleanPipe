/*
 * SPDX-FileCopyrightText: 2025 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
rootProject.name = "NewPipe"

pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven(url = "https://jitpack.io")
        maven(url = "https://repo.clojars.org")
    }
}
include(":app") // androidApp
include(":desktopApp")
include("shared")
include(":videopage")
include(":search")
include(":ui")
include(":home")
include(":library")
include(":subscriptions")
include(":upnext")
include(":channel")

// Use the local NewPipe Extractor fork (faster YouTube extraction and a fallback chain of player
// clients) instead of the upstream version pinned in gradle/libs.versions.toml.
// It is expected in a directory next to this project, called NewPipeExtractor. If it is somewhere
// else, set its path with `newpipe.extractor.dir` in local.properties. If there is no such
// directory, the pinned upstream version is used.
val localProperties = java.util.Properties().apply {
    val file = settingsDir.resolve("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val configuredExtractorPath = localProperties.getProperty("newpipe.extractor.dir")
val extractorDir = if (configuredExtractorPath != null) {
    settingsDir.resolve(configuredExtractorPath)
} else {
    listOf("../CleanPipeExtractor", "../CleanPipeExtractor-WEB-SAFARI", "../NewPipeExtractor")
        .map { settingsDir.resolve(it) }
        .firstOrNull { it.isDirectory }
        ?: settingsDir.resolve("../CleanPipeExtractor")
}
if (extractorDir.isDirectory) {
    includeBuild(extractorDir) {
        dependencySubstitution {
            substitute(module("com.github.TeamNewPipe:NewPipeExtractor"))
                .using(project(":extractor"))
        }
    }
}
