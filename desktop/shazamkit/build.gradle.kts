plugins {
    kotlin("jvm")
    alias(libs.plugins.kotlin.serialization)
}

sourceSets {
    main {
        kotlin.srcDir(rootProject.file("../shazamkit/src/main/kotlin"))
        val resDir = rootProject.file("../shazamkit/src/main/resources")
        if (resDir.exists()) {
            resources.srcDir(resDir)
        }
    }
}

dependencies {
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.ktor.client.encoding)
    testImplementation(libs.junit)
}
