# Batalla Naval

Base del juego para Android, en español, en vertical u horizontal (gira con el dispositivo). Incluye ajustes, tres temas provisorios y una galería para probarlos. Se juega en un solo dispositivo por turnos, contra la computadora o en dos dispositivos cercanos con Nearby Connections.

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

## Instalar en el dispositivo

Conectá el dispositivo por USB, habilitá la depuración USB y aceptá la autorización que aparezca en Android. Después ejecutá:

```sh
adb install -r app/build/outputs/apk/release/app-release.apk
```

También podés transferir el APK, abrirlo desde Archivos y permitir que esa app instale APKs si Android lo solicita. Si ya existe una instalación firmada con otra clave, desinstalala primero. Al desinstalarla se borran sus ajustes locales.

## Jugar contra la computadora

Desde el menú, «Jugar contra la computadora» pide el nivel y las variantes. Se juega con el nombre de Ajustes (o «Jugador» si está vacío). Solo colocás tu flota; la computadora coloca la suya al azar y dispara sola, tras una pausa corta, sobre tu flota. Solo piensa y dispara mientras mirás la partida: si abrís Recientes, tocás Inicio o abrís el diálogo de abandonar en su turno, espera, y al volver muestra que está pensando y recién entonces dispara. La partida se guarda en cada cambio y es la misma partida guardada que la de un dispositivo: empezar una nueva de cualquier modo pide confirmar el reemplazo. La revancha mantiene el nivel y las variantes y alterna quién empieza.

| Nivel | Cómo juega |
|---|---|
| Fácil | Dispara al azar y no remata lo que toca. |
| Normal | Dispara al azar; cuando toca un barco, sigue por las casillas vecinas hasta hundirlo. |
| Difícil | Barre el tablero en damero según tu barco más chico a flote y remata lo que toca. |
| Extremo | Apunta donde es más probable que haya un barco; con salvas reparte los tiros entre buscar y rematar. |

Las estrategias de cada nivel están en `engine/src/main/kotlin/com/battleship/engine/ai/Computer.kt` (`Difficulty.strategy`) y las simulaciones que las eligieron, en `docs/simulaciones.md`.

## Jugar en dos dispositivos

Usa Nearby Connections, así que los dos dispositivos necesitan los servicios de Google Play. Sin ellos, el modo muestra que no está disponible. Al entrar, la app explica para qué pide los permisos y después los solicita.

- En Android 13 o superior pide Bluetooth (buscar, anunciar y conectar) y dispositivos Wi‑Fi cercanos.
- En Android 12 pide los permisos de Bluetooth y la ubicación.
- En versiones anteriores pide solo la ubicación.

No hace falta internet.

Uno toca «Crear partida», elige las variantes y queda visible. El otro toca «Unirse» y elige la partida por el nombre del jugador. Los dos ven el mismo código y aceptan. Cada dispositivo guarda solo su flota. Los tiros viajan como mensajes y el que los recibe los resuelve. Las flotas se intercambian recién al terminar.

El protocolo está en `app/src/main/java/com/battleship/nearby/Protocol.kt`. Si cambia la forma o el significado de un mensaje, subí `PROTOCOL_VERSION`: dos versiones distintas no juegan entre sí y piden actualizar la app. Si la conexión se corta, la partida queda en pausa y los dispositivos intentan reconectarse durante un minuto.

Los tests de `app/src/test/java/com/battleship/nearby/` juegan partidas completas entre dos sesiones con un transporte falso en memoria.

## Puntos de integración

- `:engine` es Kotlin/JVM puro. El código de producción del motor entra en `engine/src/main/kotlin`.
- `MainActivity.kt` registra las rutas `local_game`, `computer_game` y `nearby_game`; las partidas de un dispositivo y contra la computadora se juegan en `local_match`.
- Cada tema implementa `BattleshipTheme` desde su paquete en `app/src/main/java/com/battleship/theme/`. En ese mismo paquete puede agregar recursos en `res/` con prefijo `naval_`, `minimal_` o `paper_` para evitar colisiones. Cada paquete tiene su propio `CREDITS.md`.
- `BattleBoard` usa posiciones de base cero (`row`, `column`) y toma las celdas de un proveedor. Las pantallas pueden usar `LocalBattleshipTheme` para renderizar la flota y los efectos, y `LocalFeedback` para reproducir los eventos según los ajustes del jugador. Arriba y a la izquierda están la proa vertical y la horizontal.
- El build incluye animaciones de Compose y soporte para fuentes descargadas y empaquetadas. Los sonidos cortos usan `SoundPool` de Android.
- Abrí **Ajustes → Galería de temas** para revisar los estados del tablero, la flota en ambas orientaciones y los cinco efectos.
