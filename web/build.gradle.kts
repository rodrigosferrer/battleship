import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose)
}

/**
 * Emulador local de Firebase para desarrollo y pruebas: `-Pbattleship.firebaseEmulator=127.0.0.1`.
 * Sin esto, la app usa el proyecto de web/firebase-config.json y las pruebas en línea no corren.
 */
val firebaseEmulatorHost: String? = providers.gradleProperty("battleship.firebaseEmulator").orNull?.trim()?.ifEmpty { null }

/** Lleva web/firebase-config.json (opcional, fuera de git; ver README) al código de la app. */
val firebaseConfig by tasks.registering {
    val file = layout.projectDirectory.file("firebase-config.json").asFile
    val out = layout.buildDirectory.dir("generated/firebaseConfig")
    val emulator = firebaseEmulatorHost?.let { "\"$it\"" }
    inputs.files(file)
    inputs.property("emulator", emulator).optional(true)
    outputs.dir(out)
    doLast {
        val value = if (!file.exists()) "null" else {
            val json = JsonSlurper().parse(file) as Map<*, *>
            val fields = listOf("apiKey", "authDomain", "databaseURL", "projectId", "appId").joinToString { key ->
                val text = json[key] as? String
                require(!text.isNullOrBlank()) { "Falta \"$key\" en ${file.path}. Copia el valor de firebaseConfig en la consola de Firebase." }
                "$key = \"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$") + "\""
            }
            "FirebaseConfig($fields)"
        }
        out.get().file("FirebaseConfigValue.kt").asFile.writeText(
            "package com.battleship.web\n\ninternal val firebaseConfig: FirebaseConfig? = $value\n" +
                "internal val firebaseEmulatorHost: String? = $emulator\n"
        )
    }
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            commonWebpackConfig { outputFileName = "web.js" }
            testTask {
                useKarma { useChromeHeadless() }
                if (firebaseEmulatorHost == null) filter.excludeTestsMatching("com.battleship.web.emulator.*")
            }
        }
        binaries.executable()
    }

    sourceSets {
        wasmJsMain {
            kotlin.srcDir(firebaseConfig)
            dependencies {
                implementation(project(":ui"))
                implementation(libs.serialization.json)
                implementation(npm("firebase", libs.versions.firebaseJs.get()))
            }
        }
        wasmJsTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.cmp.navigation)
            implementation(libs.cmp.ui.test)
        }
    }
}

// El emulador es solo para desarrollo: una web publicada con él no conectaría a nadie.
tasks.named("compileProductionExecutableKotlinWasmJs") {
    val emulator = firebaseEmulatorHost
    doFirst { check(emulator == null) { "Quita battleship.firebaseEmulator para compilar la versión de producción de la web." } }
}
