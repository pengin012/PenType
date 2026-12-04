// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
pluginManagement {
    repositories {
        google()
        if (System.getenv("PENTYPE_GOOGLE_MAVEN_MIRROR") == "1") {
            maven("https://maven-central.storage-download.googleapis.com/maven2/")
        } else {
            mavenCentral()
        }
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        if (System.getenv("PENTYPE_GOOGLE_MAVEN_MIRROR") == "1") {
            maven("https://maven-central.storage-download.googleapis.com/maven2/")
        } else {
            mavenCentral()
        }
    }
}
rootProject.name = "keyboard"
include(":mozc", ":app")
