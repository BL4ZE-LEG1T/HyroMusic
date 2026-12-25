plugins {
    kotlin("jvm")
    alias(libs.plugins.kotlin.serialization)
}

sourceSets {
    main {
        kotlin.srcDir(rootProject.file("../echomusiccanvas/src/main/kotlin"))
        val resDir = rootProject.file("../echomusiccanvas/src/main/resources")
        if (resDir.exists()) {
            resources.srcDir(resDir)
        }
    }
}

dependencies {
    implementation(project(":canvas"))
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
    implementation(libs.ktor.client.encoding)
    testImplementation(libs.junit)
}
