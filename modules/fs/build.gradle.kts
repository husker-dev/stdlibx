@file:OptIn(ExperimentalWasmDsl::class, ExperimentalKotlinGradlePluginApi::class)
@file:Suppress("UnstableApiUsage")

import com.android.build.api.withAndroid
import org.apache.tools.ant.taskdefs.condition.Os
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.maven.publish)
}

group = "com.huskerdev"
version = projectDir.parentFile.parentFile.resolve("VERSION").readText().trim()

kotlin {
    applyDefaultHierarchyTemplate {
        common {
            group("commonJvm") {
                withJvm()
                withAndroid()
            }
            group("desktop") {
                group("nativeDesktop") {
                    group("unix") {
                        group("linux") { withLinux() }
                        group("macos") { withMacos() }
                    }
                    group("mingw") { withMingw() }
                }
                group("jvm") { withJvm() }
            }
        }
    }
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    jvmToolchain(24)

    jvm {
        compilations.configureEach {
            compileTaskProvider.get().compilerOptions {
                jvmTarget = JvmTarget.JVM_11
            }
        }
    }

    // Skip Web tests on Node.js and vice versa
    listOf(
        wasmJs(), js()
    ).forEach {
        it.browser {
            testTask {
                useKarma { useChromeHeadless() }
                filter.excludeTestsMatching("com.huskerdev.stdlibx.fs.nodejs.*")
                filter.excludeTestsMatching("com.huskerdev.stdlibx.fs.WholeFileTest")
            }
        }
        it.nodejs {
            testTask {
                filter.excludeTestsMatching("com.huskerdev.stdlibx.fs.opfs.*")
                filter.excludeTestsMatching("com.huskerdev.stdlibx.fs.indexeddb.*")
            }
        }
    }

    android {
        namespace = "$group.stdlibx.fs"
        minSdk = 21
        compileSdk {
            version = release(35)
        }
        withDeviceTestBuilder {
            sourceSetTreeName = "test"
        }.configure {
            instrumentationRunner = "com.huskerdev.stdlibx.fs.FsTestRunner"
        }
    }

    listOf(mingwX64()).forEach { target ->
        target.compilations.getByName("main").cinterops.create("windowsOle") {
            definitionFile.set(project.file("src/nativeInterop/cinterop/windowsOle.def"))
        }
    }
    listOf(linuxX64(), linuxArm64()).forEach { target ->
        target.compilations.getByName("main").cinterops.create("unixFileSystemLinux") {
            definitionFile.set(project.file("src/nativeInterop/cinterop/unixFileSystemLinux.def"))
        }
    }
    if(Os.isFamily(Os.FAMILY_MAC)) {
        macosArm64()
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":modules:io"))
            implementation(libs.kotlinx.serialization.core)
            implementation(libs.kotlinx.coroutines)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.serialization.json)
        }
        getByName("androidDeviceTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.androidx.test.runner)
                implementation(libs.androidx.test.ext.junit)
            }
        }
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

mavenPublishing {
    publishToMavenCentral()

    if(project.hasProperty("sign"))
        signAllPublications()

    coordinates(group.toString(), "stdlibx-fs", version.toString())

    pom {
        name = "stdlibx-fs"
        description = "File systems for Kotlin Multiplatform"
        applyDefaultPomInfo()
    }
}
