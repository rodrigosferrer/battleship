# Batalla Naval

Base del juego para Android, en español y en vertical. Incluye ajustes, tres temas provisorios y una galería para probarlos. Las dos modalidades de juego tienen pantallas de «Próximamente».

## Compilar y correr los tests

Necesitás un JDK 17 o 21, Android SDK Platform 37.0, Build Tools 36.0.0 y Platform Tools para instalar por USB. Indicá dónde está el SDK con `ANDROID_HOME` o con `sdk.dir` en un `local.properties` local. El wrapper descarga la versión de Gradle indicada por el proyecto.

```sh
./gradlew :app:assembleDebug :engine:test
```

El APK de debug queda en `app/build/outputs/apk/debug/app-debug.apk`. La app requiere Android 8.0 (API 26) o superior y apunta a Android 17 (API 37).

## Generar el APK firmado

Si todavía no tenés una clave de distribución, creala fuera del repo. `keytool` te pide la contraseña de forma interactiva.

```sh
keytool -genkeypair -keystore "$HOME/batalla-naval.p12" -storetype PKCS12 -alias battleship -keyalg RSA -keysize 2048 -validity 10000
```

Creá `signing.properties` en la raíz del proyecto con estas claves y sustituí los valores de ejemplo.

```properties
storeFile=/ruta/al/batalla-naval.p12
storePassword=<contraseña del keystore>
keyAlias=battleship
keyPassword=<contraseña de la clave>
```

También podés definir `BATTLESHIP_STORE_FILE`, `BATTLESHIP_STORE_PASSWORD`, `BATTLESHIP_KEY_ALIAS` y `BATTLESHIP_KEY_PASSWORD`. Las variables no vacías tienen prioridad sobre las propiedades. Las rutas relativas al keystore se resuelven desde la raíz del proyecto. Guardá una copia de la clave fuera del repositorio para poder publicar futuras actualizaciones con la misma firma.

```sh
./gradlew :app:assembleRelease
```

El resultado queda en `app/build/outputs/apk/release/app-release.apk`. Si falta la configuración de firma, el empaquetado de release falla con un diagnóstico y debug sigue disponible.

## Instalar en el celular

Conectá el celular por USB, habilitá la depuración USB y aceptá la autorización que aparezca en Android. Después ejecutá:

```sh
adb install -r app/build/outputs/apk/release/app-release.apk
```

También podés transferir el APK, abrirlo desde Archivos y permitir que esa app instale APKs si Android lo solicita. Si ya existe una instalación firmada con otra clave, desinstalala primero. Al desinstalarla se borran sus ajustes locales.

## Puntos de integración

- `:engine` es Kotlin/JVM puro. El código de producción del motor entra en `engine/src/main/kotlin`.
- `MainActivity.kt` registra las rutas `local_game` y `nearby_game`.
- Cada tema implementa `BattleshipTheme` desde su paquete en `app/src/main/java/com/battleship/theme/`. En ese mismo paquete puede agregar recursos en `res/` con prefijo `naval_`, `minimal_` o `paper_` para evitar colisiones. Cada paquete tiene su propio `CREDITS.md`.
- `BattleBoard` usa posiciones de base cero (`row`, `column`) y toma las celdas de un proveedor. Las pantallas pueden usar `LocalBattleshipTheme` para renderizar la flota y los efectos, y `LocalFeedback` para reproducir los eventos según los ajustes del jugador. Arriba y a la izquierda están la proa vertical y la horizontal.
- El build incluye animaciones de Compose y soporte para fuentes descargadas y empaquetadas. Los sonidos cortos usan `SoundPool` de Android.
- Abrí **Ajustes → Galería de temas** para revisar los estados del tablero, la flota en ambas orientaciones y los cinco efectos.
