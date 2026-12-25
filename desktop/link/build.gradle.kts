plugins {
    kotlin("jvm")
    alias(libs.plugins.kotlin.serialization)
}

sourceSets {
    main {
        kotlin.srcDir(rootProject.file("../link/src/main/kotlin"))
    }
    test {
        kotlin.srcDir(rootProject.file("../link/src/test/kotlin"))
    }
}

dependencies {
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.serialization.json)
    api(libs.zxing.core)
    testImplementation(libs.junit)
    // Two clients against a real server (only when TOGETHER_SERVER is set).
    testImplementation(libs.ktor.client.okhttp)
}
