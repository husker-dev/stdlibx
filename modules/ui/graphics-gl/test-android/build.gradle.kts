plugins {
    alias(libs.plugins.android.application)
}

group = "com.huskerdev"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
}

android {
    namespace = "com.huskerdev.stdlibx.graphics.gl.test"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.huskerdev.stdlibx.graphics.gl.test"
        minSdk = 18
        targetSdk = 35
    }
}

dependencies {
    implementation(project(":modules:ui:graphics-gl"))
}
