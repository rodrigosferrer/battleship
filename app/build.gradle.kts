import java.util.Properties

plugins {
    alias(libs.plugins.android.app)
    alias(libs.plugins.compose)
    alias(libs.plugins.serialization)
}

val localSigning = Properties().apply {
    val file = rootProject.file("signing.properties")
    if (file.isFile) file.inputStream().use(::load)
}
fun signingValue(property: String, variable: String): String? =
    providers.environmentVariable(variable).orNull?.takeIf { it.isNotBlank() }
        ?: localSigning.getProperty(property)?.takeIf { it.isNotBlank() }

val releaseStore = signingValue("storeFile", "BATTLESHIP_STORE_FILE")?.let(rootProject::file)
val releaseStorePassword = signingValue("storePassword", "BATTLESHIP_STORE_PASSWORD")
val releaseAlias = signingValue("keyAlias", "BATTLESHIP_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "BATTLESHIP_KEY_PASSWORD")
val releaseSigningReady = releaseStore?.isFile == true &&
    releaseStorePassword != null && releaseAlias != null && releaseKeyPassword != null

val requireReleaseSigning by tasks.registering {
    doLast {
        check(releaseSigningReady) {
            "Configurá las cuatro claves de firma y un keystore válido. Consultá el README."
        }
    }
}

android {
    namespace = "com.battleship"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.battleship"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }
    sourceSets.named("main") {
        res.srcDirs(
            "src/main/java/com/battleship/theme/naval/res",
            "src/main/java/com/battleship/theme/minimal/res",
            "src/main/java/com/battleship/theme/paper/res",
        )
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    signingConfigs {
        if (releaseSigningReady) {
            create("release") {
                storeFile = releaseStore
                storePassword = releaseStorePassword
                keyAlias = releaseAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.findByName("release") }
    }
}

tasks.matching { it.name == "packageRelease" || it.name == "bundleRelease" }.configureEach {
    dependsOn(requireReleaseSigning)
}

dependencies {
    implementation(project(":engine"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material)
    implementation(libs.compose.animation)
    implementation(libs.compose.fonts)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.serialization.json)
    implementation(libs.play.services.nearby)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
