plugins {
    kotlin("jvm")
    alias(libs.plugins.kotlin.serialization)
}

sourceSets {
    main {
        kotlin.srcDir(rootProject.file("../simpmusic/src/main/kotlin"))
        val resDir = rootProject.file("../simpmusic/src/main/resources")
        if (resDir.exists()) {
            resources.srcDir(resDir)
        }
    }
}

dependencies {
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
}
