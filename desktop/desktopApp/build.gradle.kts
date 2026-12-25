import java.util.Properties

plugins {
    kotlin("jvm")
    alias(libs.plugins.compose.compiler)
    id("org.jetbrains.compose")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(project(":innertube"))
    implementation(project(":lrclib"))
    implementation(project(":youlyplus"))
    implementation(project(":betterlyrics"))
    implementation(project(":simpmusic"))
    implementation(project(":unison"))
    implementation(project(":kugou"))
    // Already part of innertube; named here to tell a refused session from a lost connection.
    implementation(libs.ktor.client.core)
    // Phone sign-in: encryption and the relay, shared with the Android app.
    implementation(project(":link"))
    implementation(libs.ktor.client.okhttp)
    // Reading aids for Japanese and Chinese lyrics, the same as in the Android app.
    implementation(libs.kuromoji.ipadic)
    implementation(libs.tinypinyin)

    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.foundation)
    implementation(compose.ui)
    implementation(compose.components.resources)

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")

    implementation("net.java.dev.jna:jna:5.16.0")
    implementation("net.java.dev.jna:jna-platform:5.16.0")

    testImplementation(libs.junit)
}

// Which Firebase project carries phone sign-ins. Taken from desktop/firebase.local.properties
// (kept out of git; projectId and apiKey) or else from the Android app's google-services.json, and
// written into the app's resources. Without either, "Log in with your phone" is hidden.
val relayResources = layout.buildDirectory.dir("generated/relay")
val writeRelaySettings by tasks.registering {
    val local = rootProject.file("firebase.local.properties")
    val services = rootProject.file("../app/google-services.json")
    inputs.files(listOf(local, services).filter { it.exists() })
    outputs.dir(relayResources)
    doLast {
        val settings = Properties()
        if (local.exists()) {
            local.inputStream().use(settings::load)
        } else if (services.exists()) {
            @Suppress("UNCHECKED_CAST")
            val json = groovy.json.JsonSlurper().parse(services) as Map<String, Any?>
            val project = (json["project_info"] as? Map<String, Any?>)?.get("project_id") as? String
            val clients = json["client"] as? List<Map<String, Any?>>
            val key = ((clients?.firstOrNull()?.get("api_key") as? List<Map<String, Any?>>)?.firstOrNull()?.get("current_key")) as? String
            if (project != null && key != null) {
                settings["projectId"] = project
                settings["apiKey"] = key
            }
        }
        val out = relayResources.get().file("hyro-relay.properties").asFile
        out.parentFile.mkdirs()
        out.outputStream().use { settings.store(it, null) }
    }
}
sourceSets.main { resources.srcDir(relayResources) }
tasks.named("processResources") { dependsOn(writeRelaySettings) }

// The version of the Windows app. Raise it for every release, here and as "windowsVersion" in
// update.json: Windows only upgrades to a higher number. For a test build: -PhyroVersion=1.1.1
val hyroVersion = providers.gradleProperty("hyroVersion").getOrElse("1.1.0")

compose.desktop {
    application {
        mainClass = "hyro.music.desktop.MainKt"
        buildTypes.release.proguard {
            // The default, 7.2.2, can't read Java 21; 7.9 is the first that knows Kotlin 2.3.
            version = "7.9.1"
            obfuscate = false
            optimize = false
            configurationFiles.from(project.file("proguard-rules.pro"))
        }
        nativeDistributions {
            targetFormats(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Dmg,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Deb
            )
            packageName = "HyroMusic"
            packageVersion = hyroVersion
            description = "Hyro Music for desktop"
            // The installed app ships a cut-down Java. A module missing here only fails there, with a
            // NoClassDefFoundError, never in "run". After changing libraries: gradlew suggestRuntimeModules.
            modules(
                "java.instrument",
                "java.management",
                "java.net.http",
                "jdk.crypto.ec",
                "jdk.dynalink",
                "jdk.unsupported",
            )
            // libmpv-2.dll ships inside the app: the player looks for it in the app's resources.
            appResourcesRootDir.set(layout.buildDirectory.dir("appResources"))
            windows {
                // Never change this: it is how Windows knows a new installer upgrades the old one.
                upgradeUuid = "D284E829-D281-4548-95AF-EC59CDEA5AD0"
                menu = true
                menuGroup = "Hyro Music"
                shortcut = true
                // Installs for the current user only, so no administrator prompt.
                perUserInstall = true
                dirChooser = true
                iconFile.set(project.file("icons/hyro.ico"))
            }
        }
    }
}

// Makes a failed upgrade leave the old version alone (see the script).
tasks.withType<org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask>().matching { it.name.endsWith("Msi") }.configureEach {
    val script = project.file("installer/safe-upgrade.ps1")
    inputs.file(script)
    val folder = destinationDir
    doLast {
        folder.get().asFile.listFiles { file -> file.extension == "msi" }.orEmpty().forEach { msi ->
            val process = ProcessBuilder("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script.path, "-Msi", msi.path)
                .redirectErrorStream(true).start()
            val said = process.inputStream.bufferedReader().readText().trim()
            check(process.waitFor() == 0) { "Couldn't prepare ${msi.name}: $said" }
            logger.lifecycle("${msi.name}: $said")
        }
    }
}

// Puts libmpv-2.dll where packaged apps find it (resources/mpv). Run setupMpv first if it's missing.
val copyMpv by tasks.registering(Copy::class) {
    from(layout.projectDirectory.file("mpv/libmpv-2.dll"))
    into(layout.buildDirectory.dir("appResources/windows/mpv"))
    doFirst {
        require(layout.projectDirectory.file("mpv/libmpv-2.dll").asFile.exists()) { "mpv/libmpv-2.dll is missing: run the setupMpv task first." }
    }
}
tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(copyMpv) }

tasks.register<Exec>("setupMpv") {
    group = "application"
    description = "Downloads and sets up 64-bit libmpv-2.dll for desktop audio playback."
    val ps1 = rootProject.file("../scripts/setup-mpv.ps1")
    commandLine("powershell", "-ExecutionPolicy", "Bypass", "-File", ps1.absolutePath)
}

