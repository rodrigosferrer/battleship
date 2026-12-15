import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.serialization)
}

kotlin {
    jvm { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs { nodejs() }

    sourceSets {
        commonMain.dependencies { implementation(libs.serialization.json) }
        commonTest.dependencies { implementation(kotlin("test")) }
    }
}

// Simulador de estrategias de la computadora: ./gradlew :engine:simulate --args="table"
tasks.register<JavaExec>("simulate") {
    group = "verification"
    description = "Simula estrategias de la computadora (solo, duel, table). Sin argumentos muestra la ayuda."
    val main = kotlin.jvm().compilations["main"]
    classpath = main.output.allOutputs + main.runtimeDependencyFiles!!
    mainClass.set("com.battleship.engine.ai.SimulatorKt")
    workingDir = rootProject.projectDir
}
