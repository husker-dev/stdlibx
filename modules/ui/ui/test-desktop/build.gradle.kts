@file:OptIn(ExperimentalKotlinGradlePluginApi::class)

import com.huskerdev.nativekt.gradle.*
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.nativekt)
}

group = "com.huskerdev"

kotlin {
    jvmToolchain(24)

    jvm {
        mainRun {
            mainClass.set("MainKt")
        }
    }

    listOf(
        mingwX64(),
        linuxX64(),
        linuxArm64(),
        macosArm64()
    ).forEach {
        it.binaries {
            executable {
                entryPoint = ""
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines)
            implementation(project(":modules:ui:ui"))
        }
    }
}

dependencies {
    jvmNatives(project(":modules:ui:ui", configuration = jvmNativesConfigurationName))
}