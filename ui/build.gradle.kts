import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose)
}

kotlin {
    android {
        namespace = "com.battleship.ui"
        compileSdk = 37
        minSdk = 26
        androidResources { enable = true }
        compilerOptions { jvmTarget = JvmTarget.JVM_17 }
        withHostTest {}
    }
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs { browser { testTask { useKarma { useChromeHeadless() } } } }

    sourceSets {
        commonMain.dependencies {
            api(project(":shared"))
            api(libs.cmp.foundation)
            api(libs.cmp.ui)
            api(libs.cmp.material)
            api(libs.cmp.resources)
            implementation(libs.cmp.navigation)
        }
        androidMain.dependencies {
            implementation(libs.activity.compose)
        }
        wasmJsMain.dependencies {
            api(libs.cmp.navigationevent)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.battleship.res"
}
