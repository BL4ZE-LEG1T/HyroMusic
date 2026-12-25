plugins {
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.compiler) apply false
    id("org.jetbrains.compose") version "1.7.3" apply false
    kotlin("jvm") version libs.versions.kotlin.get() apply false
}

allprojects {
    configurations.all {
        resolutionStrategy {
            force("com.google.protobuf:protobuf-javalite:4.35.0")
            force("com.github.TeamNewPipe:nanojson:c7a6c1c08d16b6d5ecded34758e6415e07be2166")
        }
        exclude(group = "com.google.protobuf", module = "protobuf-java")
    }
}

subprojects {
    plugins.withType<JavaPlugin> {
        configure<JavaPluginExtension> {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
    }

    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}

tasks.register("run") {
    dependsOn(":desktopApp:run")
    group = "application"
    description = "Runs the Hyro Music Desktop application."
}

tasks.register("setupMpv") {
    dependsOn(":desktopApp:setupMpv")
    group = "application"
    description = "Downloads and sets up 64-bit libmpv-2.dll for desktop audio playback."
}
