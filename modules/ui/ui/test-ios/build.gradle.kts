plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

group = "com.huskerdev"

kotlin {
    listOf(
        iosArm64(),
        iosSimulatorArm64(),
        iosX64()
    ).forEach {
        it.binaries.framework {
            baseName = "StdlibxUITest"
            isStatic = true
            binaryOption("bundleId", "com.huskerdev.stdlibx.ui.test.framework")
        }
    }

    sourceSets {
        iosMain.dependencies {
            implementation(project(":modules:ui:ui"))
        }
    }
}
