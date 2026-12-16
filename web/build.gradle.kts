import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose)
}

/** Lleva web/firebase-config.json (opcional, fuera de git; ver README) al código de la app. */
val firebaseConfig by tasks.registering {
    val file = layout.projectDirectory.file("firebase-config.json").asFile
    val out = layout.buildDirectory.dir("generated/firebaseConfig")
    inputs.files(file)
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
            "package com.battleship.web\n\ninternal val firebaseConfig: FirebaseConfig? = $value\n"
        )
    }
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            commonWebpackConfig { outputFileName = "web.js" }
            testTask { useKarma { useChromeHeadless() } }
        }
        binaries.executable()
    }

    sourceSets {
        wasmJsMain {
            kotlin.srcDir(firebaseConfig)
            dependencies { implementation(project(":ui")) }
        }
        wasmJsTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.cmp.navigation)
        }
    }
}
