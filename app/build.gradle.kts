import groovy.json.JsonSlurper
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

/*
 * Firebase sin el plugin de Google Services: si existe app/google-services.json se leen de ahí los
 * mismos recursos que generaría el plugin (google_app_id, firebase_database_url,
 * default_web_client_id, …) y FirebaseApp se inicia sola. Sin el archivo la app compila igual
 * (debug y release), los modos sin internet no cambian y el modo en línea queda «no configurado».
 */
val googleServices: Map<String, String> = rootProject.file("app/google-services.json").takeIf { it.isFile }?.let { file ->
    @Suppress("UNCHECKED_CAST")
    val json = JsonSlurper().parse(file) as Map<String, Any?>
    val project = json["project_info"] as Map<String, Any?>
    val clients = json["client"] as List<Map<String, Any?>>
    val client = clients.firstOrNull {
        ((it["client_info"] as Map<String, Any?>)["android_client_info"] as Map<String, Any?>)["package_name"] == "com.battleship"
    } ?: error("app/google-services.json no tiene la app com.battleship. Consultá el README.")
    val info = client["client_info"] as Map<String, Any?>
    val keys = client["api_key"] as List<Map<String, Any?>>
    val oauth = (client["oauth_client"] as List<Map<String, Any?>>?).orEmpty()
    val otherOauth = (((client["services"] as Map<String, Any?>?)?.get("appinvite_service") as Map<String, Any?>?)
        ?.get("other_platform_oauth_client") as List<Map<String, Any?>>?).orEmpty()
    val webClient = (oauth + otherOauth).firstOrNull { it["client_type"].toString() == "3" }?.get("client_id")
    buildMap {
        put("google_app_id", info["mobilesdk_app_id"].toString())
        put("google_api_key", keys.first()["current_key"].toString())
        put("project_id", project["project_id"].toString())
        put("gcm_defaultSenderId", project["project_number"].toString())
        project["firebase_url"]?.let { put("firebase_database_url", it.toString()) }
        project["storage_bucket"]?.let { put("google_storage_bucket", it.toString()) }
        webClient?.let { put("default_web_client_id", it.toString()) }
    }
}.orEmpty()

/**
 * Emulador local de Firebase para debug: `-Pbattleship.firebaseEmulator=127.0.0.1` (o
 * `battleship.firebaseEmulator=…` en local.properties), con `adb reverse tcp:9099 tcp:9099` y
 * `adb reverse tcp:9000 tcp:9000`. Vacío: se usa el proyecto real.
 */
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use(::load)
}
val firebaseEmulatorHost: String = providers.gradleProperty("battleship.firebaseEmulator").orNull
    ?: localProperties.getProperty("battleship.firebaseEmulator").orEmpty()

android {
    namespace = "com.battleship"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.battleship"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        for ((name, value) in googleServices) resValue("string", name, value)
    }
    sourceSets.named("main") {
        res.srcDirs(
            "src/main/java/com/battleship/theme/naval/res",
            "src/main/java/com/battleship/theme/minimal/res",
            "src/main/java/com/battleship/theme/paper/res",
        )
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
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
        debug { buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"${firebaseEmulatorHost.trim()}\"") }
        release {
            signingConfig = signingConfigs.findByName("release")
            buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"\"")
        }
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
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.database)
    implementation(libs.coroutines.play.services)
    implementation(libs.credentials)
    implementation(libs.credentials.play.services)
    implementation(libs.googleid)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.coroutines.test)
}
