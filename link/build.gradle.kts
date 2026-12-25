plugins {
    id("com.android.library")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "hyro.music.link"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.serialization.json)
    api(libs.zxing.core)
    testImplementation(libs.junit)
    // Two clients against a real server (only when TOGETHER_SERVER is set).
    testImplementation(libs.ktor.client.okhttp)

    coreLibraryDesugaring(libs.desugaring)
}
