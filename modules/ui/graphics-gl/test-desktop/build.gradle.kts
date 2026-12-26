@file:OptIn(ExperimentalKotlinGradlePluginApi::class)

import com.huskerdev.nativekt.gradle.*
import org.apache.tools.ant.taskdefs.condition.Os
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.nativekt)
}

group = "com.huskerdev"

kotlin {
    applyDefaultHierarchyTemplate {
        common {
            group("nativeGL") {
                withJvm()
                withLinux()
                withMacos()
                withMingw()
                withIos()
                withTvos()
            }
            group("desktop") {
                withJvm()
                group("nativeDesktop") {
                    withLinux()
                    withMacos()
                    withMingw()
                }
            }
        }
    }

    jvmToolchain(24)

    jvm {
        compilations.configureEach {
            compileTaskProvider.get().compilerOptions {
                jvmTarget = JvmTarget.JVM_11
            }
        }
        mainRun {
            mainClass.set("MainKt")
        }
    }

    wasmJs {
        browser()
        nodejs()
    }
    js {
        browser()
        nodejs()
    }

    android {
        namespace = "$group.stdlibx.graphics.gl.test"
        minSdk = 5
        compileSdk {
            version = release(29)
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

    if(Os.isFamily(Os.FAMILY_MAC)) {
        iosX64()
        iosArm64()
        iosSimulatorArm64()

        watchosArm64()
        watchosDeviceArm64()
        watchosSimulatorArm64()

        tvosArm64()
        tvosSimulatorArm64()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines)
            implementation(project(":modules:ui:graphics-gl"))
        }
    }
}

dependencies {
    jvmNatives(project(":modules:ui:graphics-gl", configuration = jvmNativesConfigurationName))
}


natives {
    add("stdlibxgraphicsgl_test")
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}