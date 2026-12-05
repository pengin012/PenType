// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

val versionProperties = providers.fileContents(rootProject.layout.projectDirectory.file("../src/Directory.Build.props")).asText

fun versionProperty(name: String): String =
    requireNotNull(Regex("<$name>([^<]+)</$name>").find(versionProperties.get())?.groupValues?.get(1)?.trim()) {
        "$name is missing from src/Directory.Build.props"
    }

android {
    namespace = "app.meltype.keyboard"
    compileSdk = 36
    ndkVersion = "28.2.13676358"
    defaultConfig {
        applicationId = "io.github.pengin012.pentype"
        minSdk = 26
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = System.getenv("MELTYPE_VERSION_CODE")?.toIntOrNull()
            ?: versionProperty("PenTypeAndroidVersionCode").toInt()
        versionName = System.getenv("MELTYPE_VERSION_NAME") ?: versionProperty("Version")
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    // Bridge to the existing C# Meltype.Core compiled as Android NativeAOT.
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }
    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
        }
        release {
            // 使わないコードを落として小さくする。残すものは mozc/consumer-rules.pro に書いてある。
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // 配布用の署名は、ビルド後に android-release.yml の apksigner で行う。
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// ライセンスの全文（リポジトリ直下の LICENSE）と android/THIRD-PARTY-NOTICES.md を、ビルドのたびにアセットへ写す（複製はコミットしない）。
abstract class CopyNotices : DefaultTask() {
    @get:InputFiles abstract val sources: ConfigurableFileCollection
    @get:InputFile abstract val fromCoreNotices: RegularFileProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction fun copy() {
        val out = outputDir.get().asFile
        out.deleteRecursively(); out.mkdirs()
        sources.files.forEach { it.copyTo(out.resolve(it.name)) }
        fromCoreNotices.get().asFile.copyTo(out.resolve("CORE-THIRD-PARTY-NOTICES.md"))
    }
}

androidComponents {
    onVariants { variant ->
        val task = tasks.register<CopyNotices>("copyNotices${variant.name.replaceFirstChar { it.uppercase() }}") {
            sources.from(rootProject.file("../LICENSE"), rootProject.file("THIRD-PARTY-NOTICES.md"),
                rootProject.file("../../../NOTICES.md"), rootProject.file("APACHE-2.0.txt"),
                rootProject.file("../licenses/benizara-MIT.txt"),
                project.fileTree("prebuilt/licenses") { include("*.txt") })
            fromCoreNotices.set(rootProject.layout.projectDirectory.file("../THIRD-PARTY-NOTICES.md"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(task, CopyNotices::outputDir)
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":mozc"))

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
