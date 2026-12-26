@file:OptIn(ExperimentalKotlinGradlePluginApi::class)

import com.huskerdev.nativekt.gradle.*
import org.apache.tools.ant.taskdefs.condition.Os
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.maven.publish)
    alias(libs.plugins.nativekt)
}

group = "com.huskerdev"
version = projectDir.parentFile.parentFile.parentFile.resolve("VERSION").readText().trim()

kotlin {
    applyDefaultHierarchyTemplate {
        common {
            group("uikit") {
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
        namespace = "$group.stdlibx.graphics.gl"
        minSdk = 5
        compileSdk {
            version = release(37)
        }
    }

    mingwX64()

    linuxX64()
    linuxArm64()

    if(Os.isFamily(Os.FAMILY_MAC)) {
        macosArm64()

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
        commonTest.dependencies {
            implementation(kotlin("test"))
        }

        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines)
            api(project(":modules:ui:ui"))
        }
    }
}

dependencies {
    jvmNatives(project(":modules:ui:ui", configuration = jvmNativesConfigurationName))
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

natives {
    add("stdlibxgraphicsgl")
}

publishing {
    publications.register<MavenPublication>("jvmNatives") {
        artifactId = jvmNativesArtifactName
        from(jvmNativesComponent)
    }
}

mavenPublishing {
    publishToMavenCentral()

    if(project.hasProperty("sign"))
        signAllPublications()

    coordinates(group.toString(), "stdlibx-graphics-gl", version.toString())

    pom {
        name = "stdlibx-graphics-gl"
        description = "Extended standard library for Kotlin Multiplatform"
        applyDefaultPomInfo()
    }
}