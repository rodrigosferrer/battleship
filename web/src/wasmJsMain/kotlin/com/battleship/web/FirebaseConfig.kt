package com.battleship.web

/**
 * La configuración de Firebase de `web/firebase-config.json`. El build la pone en [firebaseConfig],
 * que es null si el archivo no está.
 */
class FirebaseConfig(
    val apiKey: String,
    val authDomain: String,
    val databaseURL: String,
    val projectId: String,
    val appId: String,
)
