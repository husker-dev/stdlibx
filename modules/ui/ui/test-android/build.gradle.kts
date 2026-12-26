plugins {
    alias(libs.plugins.android.application)
}

group = "com.huskerdev"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
}

android {
    namespace = "com.huskerdev.stdlibx.ui.test.android"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.huskerdev.stdlibx.ui.test"
        minSdk = 29
        targetSdk = 35
    }
}

dependencies {
    implementation(project(":modules:ui:ui"))
}