import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }

dependencies {
    implementation(libs.serialization.json)
    testImplementation(libs.junit)
}

// Simulador de estrategias de la computadora: ./gradlew :engine:simulate --args="table"
tasks.register<JavaExec>("simulate") {
    group = "verification"
    description = "Simula estrategias de la computadora (solo, duel, table). Sin argumentos muestra la ayuda."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.battleship.engine.ai.SimulatorKt")
    workingDir = rootProject.projectDir
}
