@file:Suppress("UnstableApiUsage")

rootProject.name = "stdlibx"

include("modules:core")
include("modules:io")
include("modules:fs")
include("modules:process")
include("modules:font")
include("modules:display")

include("modules:ui:ui")
include("modules:ui:ui:test-desktop")
include("modules:ui:ui:test-android")
include("modules:ui:ui:test-ios")

include("modules:ui:graphics-gl")
include("modules:ui:graphics-gl:test-desktop")
include("modules:ui:graphics-gl:test-android")
include("modules:ui:graphics-gl:test-ios")

pluginManagement {
    repositories {
        mavenLocal()
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenLocal()
        mavenCentral()
        google()
    }

    versionCatalogs {
        create("libs") {
            from(files("libs.versions.toml"))
        }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

gradle.beforeProject {
    repositories.addAll(dependencyResolutionManagement.repositories)
}
