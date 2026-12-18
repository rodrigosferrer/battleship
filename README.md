# Batalla Naval

Base del juego para Android y para el navegador, en inglés («Naval Battle») y en español («Batalla Naval»), en vertical u horizontal (gira con el dispositivo). Incluye ajustes, cuatro temas (Naval moderna, Minimal plano, Retro papel y Realista) y una galería para probarlos. Se juega en un solo dispositivo por turnos, contra la computadora en dos dispositivos cercanos con Nearby Connections o en línea con un amigo, por Firebase.

## Compilar y correr los tests

Necesitás un JDK 17 o 21, Android SDK Platform 37.0, Build Tools 36.0.0 y Platform Tools para instalar por USB. Indicá dónde está el SDK con `ANDROID_HOME` o con `sdk.dir` en un `local.properties` local. El wrapper descarga la versión de Gradle indicada por el proyecto.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :ui:testAndroidHostTest :engine:allTests :shared:allTests
```

El APK de debug queda en `app/build/outputs/apk/debug/app-debug.apk`. La app requiere Android 8.0 (API 26) o superior y apunta a Android 17 (API 37).

### El código compartido entre Android y la web

Las reglas y la computadora (`:engine`) y la sesión, el protocolo, las salas, los torneos, la tabla, la campaña y los formatos de guardado (`:shared`) están escritos una sola vez, en Kotlin Multiplatform. Se compilan para la JVM, que es lo que usa la app de Android, y para la web (Wasm). Los mismos tests de `src/commonTest` corren en las dos:

```sh
./gradlew :engine:jvmTest :shared:jvmTest          # Android (JVM)
./gradlew :engine:wasmJsTest :shared:wasmJsTest    # web (Wasm sobre Node)
./gradlew :engine:compileKotlinWasmJs :shared:compileKotlinWasmJs    # solo compilar para la web
```

La primera compilación para la web descarga Node, Yarn y Binaryen; no hace falta instalarlos.

`GoldenFormatsTest` compara los mensajes y los guardados con ejemplos fijos, y `ComputerGoldenTest` los tiros de la computadora: si una plataforma escribe otro texto o tira a otra celda, fallan. Lo que cambia en cada plataforma está en cuatro piezas:

| Pieza | Interfaz en `:shared` | En Android |
| --- | --- | --- |
| Base de datos | `OnlineDatabase` | `FirebaseBackend.kt` |
| Cuenta | `OnlineBackend.uid` | `FirebaseBackend.kt` (el ingreso con Google está en `GoogleAccount`) |
| Reloj | `GameClock` | `FirebaseBackend.kt` |
| Guardado | `Storage` | `AndroidStores.kt` (SharedPreferences) |

Las pantallas, los temas, los textos, las fuentes y los sonidos están en `:ui`, en Compose Multiplatform, y los usan las dos apps. `:app` queda con lo propio de Android (la actividad, Firebase, Nearby y sus pantallas) y `:web` con lo propio del navegador. Lo que una pantalla necesita y cambia entre las dos está en `ui/src/commonMain/kotlin/com/battleship/`:

| Pieza | Qué da | En Android | En la web |
| --- | --- | --- | --- |
| `Host` (`LocalHost`) | Guardados, modos del menú, primer y segundo plano, configuración en línea, descarga de un tema | `MainActivity.kt` | `Main.kt` |
| `Feedback` (`LocalFeedback`) | Sonido y vibración | `AndroidFeedback.kt` | `WebFeedback.kt` |
| `Platform.kt` (`expect`) | «Atrás», compartir, internet, reloj, aplicar el idioma | `ui/src/androidMain` | `ui/src/wasmJsMain` |

### Textos en inglés y en español

El juego empieza en inglés, sea cual sea el idioma del teléfono o del navegador. Se cambia con «EN / ES» en el menú o en Ajustes, y la elección queda guardada. Las capturas y los nombres de botones de este documento son los del español.

Cada texto está dos veces, con la misma clave: en inglés en `ui/src/commonMain/composeResources/values/` y en español en `ui/src/commonMain/composeResources/values-es/`. Para agregar uno:

1. Escribilo en `strings.xml` de las dos carpetas. Los textos propios de un tema van en `minimal_strings.xml` o `paper_strings.xml`.
2. Usá los mismos datos (`%1$s`, `%2$d`) en los dos idiomas. Si cambia con la cantidad, usá `<plurals>` con `one` y `other`.
3. Leelo en la pantalla con `stringResource` o `pluralStringResource`. No lo guardes ya traducido en un estado ni en una partida: quedaría en el idioma anterior.
4. Corré `./gradlew :web:wasmJsBrowserTest`. `LanguageTest` falla si falta una traducción o si los datos no coinciden.

Tres textos están fuera de esas carpetas: el nombre de la app en la pantalla de inicio de Android (`app/src/main/res/values/` y `values-es/`, que sigue el idioma del teléfono) y los de la página de carga y el aviso de navegador sin soporte (`web/src/wasmJsMain/resources/index.html`).

## App web

Para abrirla en esta computadora (queda en `http://localhost:8080/`):

```sh
./gradlew :web:wasmJsBrowserDevelopmentRun
```

Para armar la versión de producción:

```sh
./gradlew :web:wasmJsBrowserDistribution
```

Queda en `web/build/dist/wasmJs/productionExecutable/`: son archivos estáticos para cualquier servidor web, en la raíz del dominio. Para publicarla en Firebase Hosting, ver «Publicar la web». Publicala en https, porque sin https el navegador no tiene Web Locks (ver «Una partida, una pestaña»).

Necesita un navegador con WasmGC: Chrome o Edge 119, Firefox 120 o Safari 18.2, o más nuevos; en iPhone, iOS 18.2. En otro navegador la página muestra un aviso con esas versiones.

El menú de la web no muestra los modos de un dispositivo ni de dispositivos cercanos. Los demás tienen cada uno su interruptor en `webModes` (`web/src/wasmJsMain/kotlin/com/battleship/web/Main.kt`). Hoy están prendidos los cuatro: las partidas contra la computadora, la campaña, «Jugar en línea» y «Torneos». Un modo apagado se ve en el menú y avisa que todavía no está disponible.

El menú de la web tiene también «App para Android», con el botón que descarga el APK y los pasos para instalarlo. El botón usa la dirección fija de la última Release de GitHub (`APK_URL` en `Screens.kt`), así que un APK nuevo no pide cambiar el sitio. En un iPhone o iPad, la pantalla avisa que se juega en el navegador y no muestra el botón. La app de Android no tiene esta opción (`Host.androidApp`).

Las partidas contra la computadora, las estadísticas y el progreso de la campaña se guardan solo en ese navegador. No pasan a otro navegador ni a otro dispositivo, y borrar los datos del sitio los elimina.

Los tests corren en Chrome sin ventana. Si Chrome no está en la ubicación habitual, indicá el ejecutable con `CHROME_BIN`.

```sh
./gradlew :web:wasmJsBrowserTest
```

Este comando deja afuera los tests que necesitan el emulador de Firebase; esos corren con `scripts/web-online-tests.sh` (ver «Tests en línea»).

### Configuración de Firebase para la web

La web lee los datos de Firebase de un solo archivo local y opcional, `web/firebase-config.json`. Está en `.gitignore`. Si no existe, los modos en línea muestran que no están configurados; si le falta una clave, el build falla y dice cuál. Los valores son los de `firebaseConfig` que da la consola de Firebase al agregar una app web:

```json
{
  "apiKey": "...",
  "authDomain": "<proyecto>.firebaseapp.com",
  "databaseURL": "https://<proyecto>-default-rtdb.firebaseio.com",
  "projectId": "<proyecto>",
  "appId": "..."
}
```

El build deja los datos en `firebaseConfig` (`FirebaseConfig?`, null sin el archivo) y la página los usa para conectarse (`BrowserFirebase`). Usá el mismo proyecto de Firebase que la app de Android: si no, el navegador y el teléfono no se encuentran en la misma sala. Los pasos en la consola están en «Configurar el proyecto real».

### Publicar la web

Si también cambia la app de Android, publicá primero el APK (ver «Publicar una versión»).

La web se publica en Firebase Hosting, en el mismo proyecto que el juego en línea (ver «Configurar el proyecto real»). Necesitás firebase-tools y tu cuenta de Google.

1. **Registrá la app web.** En la consola de Firebase, en **Configuración del proyecto → Tus apps**, agregá una app **Web**.
2. **Guardá sus datos.** Copiá los valores de `firebaseConfig` que muestra la consola en `web/firebase-config.json`, con el formato de «Configuración de Firebase para la web». Si falta `databaseURL`, es la dirección que aparece arriba de los datos en **Realtime Database**.
3. **Revisá los dominios del ingreso con Google.** En **Authentication → Configuración → Dominios autorizados** tienen que estar `<id-del-proyecto>.web.app` y `<id-del-proyecto>.firebaseapp.com`. Si falta alguno, agregalo.
4. **Revisá las reglas de la base.** En **Realtime Database → Reglas**, compará lo publicado con `database.rules.json`: tienen que ser iguales. Si no lo son, publicalas con el paso 6 de «Configurar el proyecto real». El comando del paso siguiente no las publica.
5. **Publicá.** El comando arma la versión de producción y sube solo el sitio. Si falta el proyecto o `web/firebase-config.json`, o si el proyecto es `demo-battleship`, avisa y no publica.

   ```sh
   firebase login
   scripts/publish-web.sh <id-del-proyecto>
   ```

   El sitio queda en `https://<id-del-proyecto>.web.app`.

**Los teléfonos** necesitan una app con la versión 4 del protocolo, es decir, armada desde una versión de `main` que ya incluya las salvas parciales (`PROTOCOL_VERSION = 4` en `Protocol.kt`). Con una anterior, la partida no empieza y aparece el aviso de actualizar la app.

**Para volver a una versión anterior**, en la consola abrí **Hosting**. En el historial de versiones, abrí el menú de la versión que querés y elegí **Revertir** («Roll back»). Las reglas de la base no cambian.

**Cuando publicás una versión nueva**, quien vuelve la recibe al abrir o recargar la página. El navegador pregunta por cada archivo (`Cache-Control: no-cache` en `firebase.json`) y baja solo los que cambiaron. No les pongas una caché más larga: los sonidos, las letras y los textos conservan el nombre entre versiones, y se mezclarían los viejos con los nuevos.

#### Después de publicar

- [ ] El sitio abre en una computadora y en el navegador de un teléfono.
- [ ] En la computadora, iniciá sesión con Google.
- [ ] En el navegador del teléfono, iniciá sesión con Google.
- [ ] Jugá una partida en línea completa entre la web y un teléfono con la app.

Los tres últimos necesitan el modo en línea configurado (`web/firebase-config.json`).

#### Límites gratis y consumo

El plan gratuito (Spark), según las páginas de Firebase consultadas en diciembre de 2026:

| | Límite |
|---|---|
| Espacio | 10 GB, sumando las versiones guardadas |
| Descargas | 360 MB por día según la página de precios; 10 GB por mes según la documentación de Hosting |

Si el sitio pasa el límite de descargas, Firebase lo desactiva después de un período corto de gracia, hasta el mes siguiente o hasta cambiar de plan.

Lo que baja cada visita, medido en diciembre de 2026 en Chromium con el emulador de Hosting:

| Visita | Descarga |
|---|---|
| Primera, con la caché vacía y el tema Naval | 6,1 MB |
| Otra, sin versión nueva | menos de 0,01 MB |
| La primera después de una versión nueva que cambia código y textos | 1,7 MB |

La primera visita baja solo los recursos del tema guardado (ver «Recursos de un tema»). Con 360 MB por día alcanza para unas 59 visitas nuevas diarias. El emulador no responde «sin cambios» (304) como el sitio real, así que las dos últimas filas se midieron con un proxy que agrega esa respuesta.

El consumo se ve en la consola, en **Hosting → Uso** (`https://console.firebase.google.com/project/<id-del-proyecto>/hosting/usage`). Cada versión publicada ocupa espacio; cuántas se guardan se elige en el historial de versiones, en la configuración de almacenamiento.

#### Probarla antes en el emulador

```sh
./gradlew :web:wasmJsBrowserDistribution
firebase emulators:start --project demo-battleship --only hosting
```

Queda en `http://127.0.0.1:5002/`.

### Pestaña oculta y visible

`Host.lifecycle` es la actividad en Android y la pestaña (`TabLifecycle`) en la web. Una pantalla que escucha ese ciclo de vida recibe `ON_STOP` al ocultar la pestaña y `ON_START` al volver a verla, una vez por cambio, igual que al pasar la app de Android a segundo plano.

### Una partida, una pestaña

Todas las pestañas comparten el almacenamiento del navegador. Para que dos no pisen la misma partida, `SavedGameOwner` deja que una sola sea la dueña de cada partida guardada. La app web tiene que usar una única instancia. Antes de leer o escribir su partida, un modo la pide con `Host.ownSavedGame`, que en la web usa esa instancia y en Android siempre da `true`:

```kotlin
if (host.ownSavedGame("local_match")) { /* abrir la partida */ } else { /* avisar que está abierta en otra pestaña */ }
```

- `"local_match"` cubre la partida contra la computadora, sus estadísticas y la campaña. Las pantallas la piden con `rememberWithLocalMatch`, que ya muestra el aviso.
- Los guardados se leen al abrir la página. La primera vez que una pestaña toma la partida, `Main.kt` los vuelve a leer, porque otra pestaña pudo cambiarlos.
- El nombre identifica la partida guardada; los modos que comparten guardado usan el mismo nombre.
- `owner.takenByAnotherTab("local_match")` pregunta si otra pestaña la tiene, sin tomarla.
- La partida queda libre cuando la pestaña dueña se cierra o se recarga. No hay que liberarla a mano.
- Usa Web Locks, que existe solo en https y en localhost. En otra dirección, `own` siempre da `true` y lo avisa en la consola.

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

## Publicar una versión

Publicá primero el APK y después el sitio, los dos desde el mismo commit. Si salen de versiones distintas del código, el protocolo puede no coincidir, y entonces el teléfono no puede jugar contra la web. El botón de descarga de la web no funciona hasta que publiques el primer APK.

Necesitás [GitHub CLI](https://cli.github.com/) (`gh`) con una cuenta que pueda escribir en el repositorio.

1. **Prepará la clave.** Creá la clave de distribución y `signing.properties` (ver «Generar el APK firmado»). Usá siempre la misma clave: Android no instala un APK sobre una app firmada con otra.
2. **Registrá el SHA de la clave en Firebase.** Cargá el SHA‑1 y el SHA‑256 de la clave de distribución y descargá de nuevo `app/google-services.json` (pasos 4 y 5 de «Configurar el proyecto real»). Sin el SHA, el ingreso con Google falla en ese APK.
3. **Subí la versión.** En `app/build.gradle.kts`, aumentá `versionCode` en cada publicación. Cambiá también `versionName`, que es la que ve la persona. La primera publicación puede usar el `versionCode` 1.
4. **Hacé el commit y subilo a GitHub.**
5. **Probá sin publicar.** El comando arma el APK, hace todas las revisiones y muestra el SHA de la firma. Comparalo con el de Firebase.

   ```sh
   gh auth login
   scripts/publish-apk.sh --dry-run
   ```

6. **Publicá el APK.**

   ```sh
   scripts/publish-apk.sh
   ```

   Crea la Release `android-<versionCode>` con el archivo `naval-battle.apk`. No publica nada, y dice qué falta, en cada uno de estos casos:

   - Faltan los datos de firma o `app/google-services.json`.
   - Hay cambios sin commitear, o el commit no está en GitHub.
   - El `versionCode` no es mayor que el último publicado.
7. **Publicá el sitio desde el mismo commit**, con `scripts/publish-web.sh <id-del-proyecto>` (ver «Publicar la web»).

Un teléfono que tiene el APK de debug, o uno firmado con otra clave, tiene que desinstalarlo una vez y pierde sus datos locales. Las actualizaciones siguientes con la misma clave los conservan.

## Instalar en el dispositivo

Conectá el dispositivo por USB, habilitá la depuración USB y aceptá la autorización que aparezca en Android. Después ejecutá:

```sh
adb install -r app/build/outputs/apk/release/app-release.apk
```

También podés transferir el APK, abrirlo desde Archivos y permitir que esa app instale APKs si Android lo solicita. Si ya existe una instalación firmada con otra clave, desinstalala primero. Al desinstalarla se borran sus ajustes locales.

## Reglas de la partida

Las reglas se eligen en un mismo selector, que usan las cinco pantallas de configuración (un dispositivo, contra la computadora, dos dispositivos, sala en línea y torneo). Hoy son cinco interruptores (repetir turno al acertar, barcos que pueden tocarse, salvas, ocultar barcos al final y tiros especiales) y el tamaño del tablero.

`GameConfig` guarda además otros ajustes, y **cada uno llega con su función**: hasta entonces su control no aparece y el juego no cambia.

| Ajuste | Valores (en negrita, el de siempre) | Dónde se elige |
|---|---|---|
| Tamaño del tablero | Chico 8×8, **Clásico 10×10**, Grande 12×12 | Las cinco pantallas |
| Tiros especiales | **No**, sí | Las cinco pantallas |
| Tiempo por turno | **Sin límite**, 30 s, 60 s | Dos dispositivos, en línea y torneo |

### Tamaño del tablero

| Tablero | Celdas | Flota |
|---|---|---|
| Chico | 8×8, A1…H8 | 4 barcos: acorazado (4), crucero (3), submarino (3) y destructor (2); sin portaaviones |
| **Clásico** | 10×10, A1…J10 | 5 barcos: portaaviones (5), acorazado (4), crucero (3), submarino (3) y destructor (2) |
| Grande | 12×12, A1…L12 | Los mismos 5 barcos que el clásico |

Todo lo que cuenta barcos (barcos a flote, fin de la partida, informes del rival) usa la flota del tamaño elegido, y el tope de tiros en cola, las celdas de ese tablero. Los cuatro niveles de la computadora juegan en los tres tamaños con las mismas estrategias: en las simulaciones de `docs/simulaciones.md` (sección «Niveles en el tablero…») el orden Fácil > Normal > Difícil > Extremo en tiros promedio se cumple en los tres tamaños y las ocho variantes. Los torneos aceptan informes de hasta 144 tiros (12×12): **hay que volver a publicar `database.rules.json`** en el proyecto real (paso 6 de «Configurar el proyecto real»); con las reglas anteriores, un informe de más de 100 tiros se rechaza. Las capturas de colocación y batalla en 8×8 y 12×12, con los tres temas, en vertical y horizontal (360×640 dp), están en `docs/capturas/tamanos/`.

Qué controles se ven lo decide una lista única en `AvailableRules.kt`; cada función enciende su entrada. Quien se une a una sala, a una partida de dos dispositivos o a un torneo ve las reglas del anfitrión, y una regla nueva que no está en su valor por defecto aparece en ese resumen.

Cada pantalla de configuración abre con las últimas reglas usadas en ese modo (y, contra la computadora, el último nivel). Se guardan en el dispositivo, por separado para cada uno de los cinco modos, al empezar la partida o al crear la sala o el torneo, no al mover un interruptor. Unirse a lo de otro no cambia lo recordado.

### Salvas

Con «Salvas», en cada turno se dispara **desde 1 tiro hasta uno por cada barco propio a flote** (nunca más que las casillas sin disparar). El botón se habilita con la primera casilla marcada y muestra cuántas hay del máximo: «Disparar salva (2/5)». Los tiros que no se usan se pierden: no pasan al turno siguiente. El turno pasa o se repite igual que con la salva completa. La computadora siempre dispara todos sus tiros. Vale en todos los modos.

### Tiros especiales

Con «Tiros especiales» (por defecto no, y se juega como siempre) cada jugador, también la computadora, tiene **un sonar y una bomba en cruz por partida**. La batalla muestra cuántos le quedan de cada uno («Sonar ×1», «Bomba ×1»): se toca uno, se elige el centro en el tablero del rival (se marcan las casillas que alcanza) y se confirma. Usar uno ocupa el turno entero.

- **Sonar**: mira el cuadrado de 3×3 alrededor del centro (cortado en los bordes: 4 casillas en una esquina, 6 en un borde, 9 en el medio) y, en cada casilla todavía sin disparar, dice si hay parte de un barco. No hace daño ni hunde nada; esas casillas quedan marcadas (barco o agua, con una marca propia en cada tema) y se pueden disparar después. Nunca repite turno.
- **Bomba en cruz**: dispara al centro y a sus 4 vecinas (arriba, abajo, izquierda, derecha) que estén en el tablero y sin disparar: 5 casillas en el medio, 4 en un borde, 3 en una esquina. Cada una es un tiro normal: agua, tocado o hundido.

Con las otras reglas:

- **Salvas**: el especial reemplaza la salva entera de ese turno.
- **Repetir turno al acertar**: si la bomba toca algún barco, se repite el turno; el sonar nunca repite.
- **Ocultar barcos al final**: las casillas con barco que encontró el sonar cuentan como descubiertas y se ven en el tablero final.
- **Tiempo por turno**: si se acaba el tiempo, se dispara normal; nunca se usa un especial.

**Estadísticas y torneos**: cada casilla de la bomba cuenta como un tiro (y como un acierto si toca un barco); el sonar no cuenta como tiro. La precisión de los torneos (aciertos/tiros) sale de esos números.

La computadora usa los dos en todos los niveles, con lo mismo que vería una persona. Fácil los usa en momentos y lugares al azar; Normal, Difícil y Extremo usan la bomba para rematar un barco tocado o encontrado por el sonar, centrada donde alcanza más casillas prometedoras y solo si cubre más casillas que los tiros del turno, y el sonar para buscar, centrado donde esperan más barcos, cuando el turno vale 2 tiros o menos (con salvas, recién cuando les quedan 2 barcos a flote o menos; si no llega ese momento, no lo usan). En las simulaciones de `docs/simulaciones.md` (sección «Niveles en el tablero … con tiros especiales») el orden Fácil > Normal > Difícil > Extremo se cumple en los tres tamaños.

En dos dispositivos y en línea, los especiales viajan en el mensaje de salva del protocolo: el que recibe responde el sonar y resuelve la bomba sobre su propia flota, como cualquier tiro, y la flota nunca viaja antes del final. Las partidas guardadas (un dispositivo, contra la computadora, en línea) vuelven con los especiales que quedan y las marcas del sonar. Las reglas viven en `engine/src/commonMain/kotlin/com/battleship/engine/Shots.kt` (`SpecialShot`) y `GameState.kt`; los tests, en `engine/src/commonTest/kotlin/com/battleship/engine/SpecialShotsTest.kt`. Capturas: `docs/capturas/tiros-especiales/`.

### Tiempo por turno

En dos dispositivos, en línea y en los torneos, quien crea la partida, la sala o el torneo elige «Tiempo por turno»: sin límite (por defecto, se juega como siempre), 30 s o 60 s. Un dispositivo y contra la computadora no tienen reloj y sus pantallas no muestran la opción.

- Los dos dispositivos ven lo que queda: grande el que tiene el turno, chico el que espera. Los últimos 10 segundos se resaltan en el color de error del tema (Naval, Minimal y Papel).
- El reloj arranca cuando terminan de verse el resultado y el efecto del tiro anterior (y en el primer turno, el sorteo). La ubicación de la flota no tiene tiempo.
- Si se acaba el tiempo, el dispositivo que tiene el turno dispara por la persona: primero las casillas que había marcado o elegido y, hasta completar los tiros del turno (1 o los de la salva), casillas al azar sin disparar. Un aviso corto dice que se acabó el tiempo. Nunca usa un tiro especial. El que espera nunca dispara por el otro.
- Con «Repetir turno al acertar», cada turno repetido empieza con el reloj entero.
- Mientras la partida está en pausa (se cortó la conexión, o la app en línea pasó a segundo plano) el reloj se detiene. Al seguir continúa con lo que le quedaba, nunca menos de 10 s. Al retomar una partida en línea después de cerrar la app, el reloj vuelve con lo que tenía guardado, también con 10 s como mínimo.

El reloj vive en `NearbySession` (sección «Reloj del turno»); los tests están en `shared/src/commonTest/kotlin/com/battleship/nearby/TurnTimerTest.kt` y `OnlineResumeTest.kt`. Capturas: `docs/capturas/tiempo-por-turno/`.

El protocolo entre dispositivos pasó a la **versión 3** porque `GameConfig` suma esos campos: un dispositivo con la versión 2 y otro con la 3 no juegan y piden actualizar la app. Las partidas guardadas, salas y torneos anteriores se cargan con 10×10, sin tiros especiales y sin tiempo por turno.

Después pasó a la **versión 4** por las salvas parciales (ver «Salvas»): una app con la versión 3 rechaza sin contestar una salva con menos tiros que el máximo, y la partida quedaría esperando. Un dispositivo con la versión 3 y otro con la 4 no juegan y piden actualizar la app. Lo guardado antes se carga igual.

## Jugar contra la computadora

Desde el menú, «Jugar contra la computadora» pide el nivel y las variantes. Se juega con el nombre de Ajustes (o «Jugador» si está vacío). Solo colocás tu flota; la computadora coloca la suya al azar y dispara sola, tras una pausa corta, sobre tu flota. Solo piensa y dispara mientras mirás la partida: si abrís Recientes, tocás Inicio o abrís el diálogo de abandonar en su turno, espera, y al volver muestra que está pensando y recién entonces dispara. La partida se guarda en cada cambio y es la misma partida guardada que la de un dispositivo: empezar una nueva de cualquier modo pide confirmar el reemplazo. La revancha mantiene el nivel y las variantes y alterna quién empieza.

| Nivel | Cómo juega |
|---|---|
| Fácil | Dispara al azar y no remata lo que toca. |
| Normal | Dispara al azar; cuando toca un barco, sigue por las casillas vecinas hasta hundirlo. |
| Difícil | Barre el tablero en damero según tu barco más chico a flote y remata lo que toca. |
| Extremo | Apunta donde es más probable que haya un barco; con salvas reparte los tiros entre buscar y rematar. |

Las estrategias de cada nivel están en `engine/src/commonMain/kotlin/com/battleship/engine/ai/Computer.kt` (`Difficulty.strategy`) y las simulaciones que las eligieron, en `docs/simulaciones.md`.

### Campaña

«Campaña», junto a «Jugar contra la computadora» en el menú, son diez batallas fijas contra la computadora que suben de dificultad. La pantalla de la campaña muestra cada batalla con su estado (ganada, actual o bloqueada), su nivel, su tablero y sus reglas. Al principio solo está abierta la batalla 1; ganar la batalla actual abre la siguiente. Las batallas ya ganadas se pueden volver a jugar sin perder el progreso, ganes o pierdas.

Cada batalla se juega como una partida contra la computadora con ese nivel y esas reglas: colocación, batalla, pantalla final y continuar tras cerrar la app. Usa la misma partida guardada que los otros modos, así que empezar una batalla con otra partida en curso pide confirmar el reemplazo. La pantalla final no tiene revancha: tras ganar ofrece «Siguiente batalla», tras perder «Reintentar», y siempre «Volver a la campaña». Ganar la batalla 10 completa la campaña; sigue completa y todas las batallas quedan para volver a jugar. Cada partida de la campaña suma una vez a las estadísticas de su nivel, como cualquier partida contra la computadora. No hay tiempo por turno.

| # | Nivel | Tablero | Reglas |
|---|---|---|---|
| 1 | Fácil | Chico (8×8) | Clásicas |
| 2 | Fácil | Clásico (10×10) | Repetir turno al acertar |
| 3 | Normal | Chico (8×8) | Barcos pueden tocarse |
| 4 | Normal | Clásico (10×10) | Ocultar barcos al final |
| 5 | Normal | Clásico (10×10) | Tiros especiales |
| 6 | Difícil | Clásico (10×10) | Salvas |
| 7 | Difícil | Grande (12×12) | Repetir turno al acertar |
| 8 | Difícil | Clásico (10×10) | Barcos pueden tocarse, tiros especiales |
| 9 | Extremo | Clásico (10×10) | Salvas, tiros especiales |
| 10 | Extremo | Grande (12×12) | Barcos pueden tocarse, tiros especiales |

Por qué este orden: el nivel nunca baja, y cada nivel presenta las reglas de a una antes de combinarlas. Las dos primeras batallas, en Fácil, enseñan el juego en un tablero chico y después «repetir turno», que ayuda a quien acierta. Normal suma de a una las variantes que cambian cómo se busca: barcos pegados en el tablero chico, ocultar barcos al final y, en la batalla 5, los tiros especiales. Difícil trae las salvas y el tablero grande por separado, y después combina una variante con los especiales. Extremo cierra con dos combinaciones; la última es en 12×12, el tablero más largo de barrer, con barcos que pueden tocarse. Así aparecen los tres tamaños, las cuatro variantes y los tiros especiales, que llegan a más tardar en la batalla 5. La lista está en `shared/src/commonMain/kotlin/com/battleship/game/Campaign.kt` (`Campaign.battles`) y sus reglas se prueban en `CampaignTest`.

El progreso se guarda en el dispositivo, en las preferencias propias `campaign` (clave `won`: cuántas batallas seguidas se ganaron), separadas de `local_match`, `computer_stats` y `remembered_rules`. Sobrevive a cerrar la app y a las actualizaciones. «Reiniciar campaña» lo borra tras pedir confirmación y deja abierta solo la batalla 1; las estadísticas no cambian. La partida guardada recuerda a qué batalla pertenece (clave `campaign`), así que al continuarla sigue siendo esa batalla, y ganarla abre la siguiente una sola vez. Capturas: `docs/capturas/campana/`.

## Jugar en dos dispositivos

Usa Nearby Connections, así que los dos dispositivos necesitan los servicios de Google Play. Sin ellos, el modo muestra que no está disponible. Al entrar, la app explica para qué pide los permisos y después los solicita.

- En Android 13 o superior pide Bluetooth (buscar, anunciar y conectar) y dispositivos Wi‑Fi cercanos.
- En Android 12 pide los permisos de Bluetooth y la ubicación.
- En versiones anteriores pide solo la ubicación.

No hace falta internet.

Uno toca «Crear partida», elige las variantes y queda visible. El otro toca «Unirse» y elige la partida por el nombre del jugador. Los dos ven el mismo código y aceptan. Cada dispositivo guarda solo su flota. Los tiros viajan como mensajes y el que los recibe los resuelve. Las flotas se intercambian recién al terminar. Con la variante «Ocultar barcos al final» se siguen intercambiando, pero la pantalla final muestra del rival solo lo que descubriste.

El protocolo está en `shared/src/commonMain/kotlin/com/battleship/nearby/Protocol.kt`. Si cambia la forma o el significado de un mensaje, subí `PROTOCOL_VERSION`: dos versiones distintas no juegan entre sí y piden actualizar la app. Si la conexión se corta, la partida queda en pausa y los dispositivos intentan reconectarse durante un minuto.

Los tests de `shared/src/commonTest/kotlin/com/battleship/nearby/` juegan partidas completas entre dos sesiones con un transporte falso en memoria.

## Jugar en línea (Firebase)

El modo en línea usa Firebase Authentication (inicio de sesión con Google) y Realtime Database. Alcanza el plan gratuito Spark: no hay Cloud Functions. Sin configurar Firebase, la app compila y funciona igual. En ese caso, «Jugar en línea» muestra que el modo no está configurado.

Desde el menú, «Jugar en línea» pide iniciar sesión con Google si no hay sesión, y avisa si no hay internet. Después:

- **Crear sala:** elegís las variantes y la app muestra el código de 6 letras en grande, con «Compartir código» para mandarlo por el menú de compartir. En la web, si el navegador no tiene ese menú, copia el texto y lo avisa; el texto suma la dirección de la página. Mientras esperás a tu amigo podés cancelar, y la sala se borra.
- **Unirme con un código:** escribís el código (no importan las mayúsculas ni los espacios). «No existe» y «sala llena» se muestran en la misma pantalla. Al entrar ves las reglas del anfitrión antes de ubicar tu flota.

La partida es la misma que en dos dispositivos: las mismas pantallas de ubicar la flota, de batalla y de fin, con revancha y abandono (quien abandona pierde y el otro lo ve). Si uno pierde la conexión, pasa la app a segundo plano u oculta la pestaña, los dos ven la partida en pausa y esperan hasta 5 minutos. Si vuelve, sigue donde quedó, sin tiros perdidos ni repetidos. Si no vuelve, la partida termina sin ganador. Si el otro sale de la partida mientras no hay conexión, también termina sin ganador, y el aviso lo dice. Las capturas están en `docs/capturas/en-linea/`.

Se juega igual desde la app de Android y desde el navegador, en cualquier combinación: la sala, el código y las reglas de la base son los mismos. En la web, además:

- Al recargar la página en plena partida, el menú ofrece «Continuar».
- El modo en línea se usa en una sola pestaña por navegador. La segunda avisa que está abierto en otra y no toca la partida.
- Unirte con tu cuenta a una sala en la que esa cuenta ya juega muestra un aviso y no afecta la partida. Esto vale también en Android.
- Si la ventana de Google se cierra o el navegador la bloquea, la pantalla lo dice y podés probar de nuevo.

### Configurar el proyecto real

1. En la [consola de Firebase](https://console.firebase.google.com/), creá un proyecto. Google Analytics no hace falta.
2. En **Authentication → Método de acceso**, activá **Google** y elegí un correo de asistencia.
3. En **Realtime Database**, creá una base en modo bloqueado. Las reglas se publican en el paso 7.
4. En **Configuración del proyecto → Tus apps**, agregá una app Android con el paquete `com.battleship`. Cargá el SHA‑1 y el SHA‑256 de la clave de debug y de la clave de distribución. Sin el SHA de la clave con la que firmaste el APK, el inicio de sesión con Google falla. Para obtenerlos:

   ```sh
   ./gradlew :app:signingReport            # clave de debug (y la de distribución si está configurada)
   keytool -list -v -keystore "$HOME/batalla-naval.p12" -alias battleship   # clave de distribución
   ```

5. Después de cargar los SHA, descargá `google-services.json` y guardalo en `app/google-services.json`. Si lo descargás antes, falta el ID de cliente web que pide el inicio de sesión. El archivo está en `.gitignore`, así que no lo subas al repo. El build lo lee solo y no usa el plugin de Google Services. Si el archivo no está, el modo en línea queda como «no configurado».
6. Para la web, en **Configuración del proyecto → Tus apps**, agregá una app web y copiá sus datos en `web/firebase-config.json` (ver «Configuración de Firebase para la web»). En **Authentication → Configuración → Dominios autorizados**, agregá el dominio donde publiques la página. Sin eso, la ventana de Google falla.
7. Para publicar las reglas de `database.rules.json`, usá [firebase-tools](https://firebase.google.com/docs/cli). La configuración está en `firebase.json`.

   ```sh
   firebase login
   firebase deploy --only database --project <id-del-proyecto>
   ```

   Con estas reglas, solo los usuarios con sesión pueden usar la base. Cada sala la leen y la escriben únicamente sus dos jugadores, nadie entra a una sala llena y ningún jugador puede escribir como el otro.

### Salas

Cada sala tiene un código de 6 letras, sin caracteres que se confundan (por ejemplo `0/O` o `1/I/L`). Un tercer jugador recibe «sala llena» y un código desconocido, «no existe». La sala se borra cuando un jugador sale o cuando termina la partida. Si una sala no se borra, a las 24 horas deja de bloquear su código.

Los mensajes de la partida usan el mismo protocolo que Nearby (`Wire`, `Envelope` y el enlace confiable). `RoomTransport` implementa el `Transport` de Nearby sobre la sala, y la presencia se basa en `.info/connected` y `onDisconnect`.

Además de la presencia, cada jugador escribe un `hello` nuevo en `players/{uid}` cada vez que empieza a saludar, salvo cuando contesta a uno que termina en `~`. Si la sesión corta por silencio sin que el servidor note la caída, el transporte no vuelve a saludar hasta ver que cambia la presencia o el `hello` del otro. Así la espera de reconexión no se reinicia con saludos que nadie contesta.

Un `hello` que termina en `~` no espera respuesta, y el otro lo contesta sin cambiar el suyo. Si cada uno contestara siempre con un `hello` nuevo, después de dos cortes casi juntos los dos se reconectarían sin parar y el reloj del turno quedaría en 0.

### Volver a entrar a una sala

Cada dispositivo recuerda la última sala a la que entró. Si la persona escribe de nuevo ese código, vuelve a su sala, esté o no el rival. Con la misma cuenta desde otro dispositivo, la app avisa que ya está en esa sala y no corta la partida del primero.

### Emulador local

Necesitás firebase-tools y Java 21. El proyecto de demostración `demo-battleship` no requiere una cuenta.

```sh
firebase emulators:start --project demo-battleship --only auth,database
adb reverse tcp:9099 tcp:9099
adb reverse tcp:9000 tcp:9000
./gradlew :app:installDebug -Pbattleship.firebaseEmulator=127.0.0.1
```

En lugar del `-P`, también podés poner `battleship.firebaseEmulator=127.0.0.1` en `local.properties`. Solo el build de debug usa el emulador. «Iniciar sesión con Google» usa una credencial falsa que acepta el emulador de Auth («Cuenta de prueba»), sin cuentas reales.

Usá `adb reverse` con `127.0.0.1` y no `10.0.2.2`. El emulador de Realtime Database le indica al cliente que se reconecte a `127.0.0.1:9000`, y con `10.0.2.2` la reconexión falla después de un corte. Con `adb reverse`, además, funciona igual en un dispositivo físico por USB.

#### La web con el emulador

Con los emuladores de Firebase levantados, abrí la página con la misma propiedad:

```sh
./gradlew :web:wasmJsBrowserDevelopmentRun -Pbattleship.firebaseEmulator=127.0.0.1
```

«Iniciar sesión con Google» abre la ventana del emulador de Auth, donde creás o elegís una cuenta de prueba. Con la propiedad, la página usa el emulador aunque exista `web/firebase-config.json`. El build de producción de la web no acepta la propiedad y falla.

La web lee la propiedad de `-P` o de `gradle.properties`, no de `local.properties`.

#### Un navegador contra un teléfono en esta computadora

1. Levantá los emuladores de Firebase y hacé los dos `adb reverse` de arriba.
2. Instalá la app en el teléfono o en el emulador de Android con `:app:installDebug -Pbattleship.firebaseEmulator=127.0.0.1`.
3. Abrí la web en esta computadora con el comando anterior.
4. Iniciá sesión en los dos. Creá la sala en uno y escribí el código en el otro.

Para dos navegadores, usá dos perfiles o una ventana de incógnito: dos pestañas del mismo perfil comparten la sesión y la partida.

### Tests en línea

Los tests instrumentados de `app/src/androidTest/java/com/battleship/online/` corren contra el emulador. Cubren:

- crear una sala y unirse;
- sala llena y código inexistente;
- unicidad del código y salas de más de 24 horas;
- mensajes en orden y presencia al desconectarse;
- borrado de la sala;
- las reglas: un tercer usuario y un usuario sin sesión quedan afuera;
- dos sesiones de juego que se tiran unos tiros por la sala, y una que pierde el servidor en plena batalla y vuelve sin tiros perdidos ni repetidos;
- el saludo después de un corte por silencio (`hello`);
- volver a entrar a la propia sala solo desde el dispositivo que entró.

Los tests de `shared/src/commonTest/kotlin/com/battleship/online/` juegan partidas en línea completas (`onlineSession`, con la espera de 5 minutos) sobre el transporte falso de Nearby: con y sin salvas, revancha, abandono, un corte de un minuto y uno de más de 5 minutos. `OnlineServicesTest` prueba las salas, su transporte y los torneos sobre una base en memoria.

Con un emulador de Android o un dispositivo conectado, corré:

```sh
scripts/online-tests.sh                      # ANDROID_SERIAL=emulator-5554 si hay varios dispositivos
```

El script hace los `adb reverse`, levanta los emuladores de Firebase, corre los tests y los apaga.

Los tests de la web están en `web/src/wasmJsTest/kotlin/com/battleship/web/emulator/` y corren en Chrome sin ventana contra el emulador, con varias cuentas en la misma página. Cubren la base sobre el SDK de JavaScript, las salas, partidas completas (clásica, 8×8 y 12×12, con salvas, tiros especiales y 30 segundos por turno), revancha, abandono, corte y recarga en plena batalla, espera agotada (con un plazo corto en lugar de los 5 minutos), versiones distintas y que la flota rival no llega antes del final. `BrowserTournamentTest` cubre los torneos (ver «Tests de torneos»). No necesitan un dispositivo Android:

```sh
scripts/web-online-tests.sh
```

## Torneos

Una liga de todos contra todos, de 3 a 8 jugadores, sobre el mismo Firebase que el modo en línea (Auth con Google y Realtime Database, sin Cloud Functions). Desde el menú, «Torneos» pide iniciar sesión con Google si no hay sesión. Si Firebase no está configurado o no hay internet, lo dice y vuelve al menú.

- **Mis torneos:** los que creaste y los que te anotaste, con su estado: inscripción, en juego o cerrado.
- **Crear torneo:** le ponés un nombre y elegís las variantes, que quedan fijas para todo el torneo. La app muestra un código de 6 letras con «Compartir código». Quien organiza queda anotado como jugador.
- **Anotarme con un código:** no importan las mayúsculas ni los espacios. «No existe», «ya empezó» y «está completo» (8 anotados) se muestran en la misma pantalla. Antes de empezar, cualquiera puede salir y quien organiza puede sacar a alguien.
- **Empezar:** solo quien organiza, con 3 anotados o más. Se cierra la inscripción y quedan definidas todas las partidas, una por pareja.
- **Tabla de posiciones:** la ven todos los anotados y se actualiza sola: jugadas, ganadas, perdidas y precisión. Ordena por ganadas. Entre empatados define el resultado entre ellos (si son 3 o más, las ganadas entre ellos), después la precisión en el torneo, y si siguen iguales comparten el puesto. Cada jugador ve además sus partidas, pendientes y jugadas, y quiénes tienen el torneo abierto ahora.
- **Cerrar:** solo quien organiza, con confirmación. Las partidas sin jugar o sin confirmar no cuentan. El torneo cerrado muestra la tabla final y el campeón, y queda en la lista como historial hasta que quien organiza lo borra.

Las capturas están en `docs/capturas/torneos/`.

En la web, los torneos y «Jugar en línea» comparten la partida guardada. Por eso los usa una sola pestaña a la vez (ver «Una partida, una pestaña»).

### Jugar las partidas

Con el torneo en juego, cada partida pendiente de «Mis partidas» tiene el botón **«Jugar»**. La partida es la del modo en línea, con las reglas del torneo: ubicar la flota, batalla, final, la espera de 5 minutos si alguien pierde la conexión y volver a la partida si la app se cerró. El protocolo no cambió.

- **Sin código:** quien toca «Jugar» primero crea la sala y espera; puede cancelar, y la partida vuelve a pendiente. El rival, al abrir el torneo, ve «<nombre> te está esperando» y entra con un toque. Si los dos tocan a la vez queda una sola sala y los dos terminan en ella.
- **Una a la vez:** mientras jugás una partida del torneo no podés empezar otra. Tampoco con una partida en línea sin terminar.
- **La misma cuenta en otro dispositivo:** abrir ahí el torneo no toca la partida en juego, y «Jugar» avisa que la cuenta ya la juega desde otro dispositivo. Vale mientras haya alguien conectado a la sala, aunque sea solo el rival, que espera a que vuelvas. Cuando no queda nadie, abrir el torneo o tocar «Jugar» desde cualquier dispositivo de la cuenta borra esa sala y la partida vuelve a pendiente: así no queda trabada si perdiste el dispositivo o borraste los datos del navegador. Si esperabas al rival a solas y pasaste la app a segundo plano, tampoco hay nadie: abrir el torneo en otro dispositivo cancela esa espera.
- **El resultado se anota solo:** al terminar, cada dispositivo escribe su informe (ganador, tiros y aciertos propios) una sola vez. Si la app se cerró antes de escribirlo, se escribe la próxima vez que se abre el torneo. La tabla suma la partida cuando llegaron los dos informes.
- **Abandonar:** con la batalla empezada es una derrota (el diálogo lo avisa) y los dos informes lo dicen. Abandonar mientras se ubica la flota, o que la partida termine sin ganador porque nadie volvió en 5 minutos, la deja pendiente para jugarla de nuevo.
- **Final sin revancha:** el botón de la pantalla final vuelve al torneo.
- **Torneo cerrado a mitad de una partida:** la partida se termina igual, pero su resultado no cuenta.

### Qué guarda la base

Los torneos viven en `tournaments/{código}`, aparte de las salas (`rooms`) y sus códigos (`codes`): un código de torneo y uno de sala pueden coincidir sin molestarse.

| Ruta | Contenido |
| --- | --- |
| `owner`, `name`, `createdAt`, `config` | Quién organiza, el nombre (hasta 40 caracteres), la fecha y las reglas (el mismo JSON de `GameConfig` que usan las salas). No cambian. |
| `state` | `signup` (inscripción), `playing` (en juego) o `closed` (cerrado). Solo avanza, y solo lo cambia quien organiza. |
| `slots/{0..7}` | El uid que ocupa cada uno de los 8 lugares. El 0 es de quien organiza. |
| `players/{uid}` | `name` y `slot` de cada anotado. |
| `presence/{uid}` | `true` mientras ese jugador tiene el torneo abierto (`.info/connected` y `onDisconnect`). |
| `reports/{uid}/{rival}` | El informe de `uid` sobre su partida contra `rival`: `winner` (uid del ganador), `shots` y `hits` propios. |
| `games/{a}/{b}` | La partida entre `a` y `b` (uids, `a` < `b`) que se está por jugar o se está jugando: `room` (el código de la sala) y `host` (quién la creó y espera). Se borra al terminar o al cancelar. |
| `playing/{uid}` | El uid del rival contra quien `uid` está jugando ahora. Es lo que impide dos partidas a la vez. |

`userTournaments/{uid}/{código}` es el índice privado de cada jugador para armar «Mis torneos».

Las partidas no se guardan: son todas las parejas de anotados una vez que el torneo empezó. `games` y `playing` solo dicen cuáles están en juego; la sala es una sala común del modo en línea (`rooms/{código}`). Un resultado entra en la tabla solo cuando los dos informes de la pareja nombran al mismo ganador. Con un solo informe la partida figura «por confirmar» y no cuenta; si los informes no coinciden, tampoco. El código de torneo es único entre los torneos que existen; se libera al borrar el torneo.

### Reglas de la base

`database.rules.json` suma los bloques `tournaments` y `userTournaments`; las reglas de salas y códigos no cambiaron. **Hay que volver a publicarlas** en el proyecto real (paso 6 de «Configurar el proyecto real») para que los torneos funcionen: con las reglas anteriores, toda lectura o escritura de torneos se rechaza. Jugar las partidas agregó `games` y `playing` dentro de `tournaments/{código}`: con las reglas publicadas antes de ese cambio, «Jugar» se rechaza.

- Sin sesión no se puede hacer nada. Con sesión, cualquiera puede leer solo `state` y `slots` de un torneo (hace falta para anotarse); el resto lo leen únicamente los anotados.
- Anotarse es ocupar un lugar vacío con el propio uid, solo durante la inscripción; con los 8 ocupados no entra nadie más.
- Solo quien organiza empieza (con 3 lugares ocupados o más), cierra, saca a otro o borra el torneo. Cada uno puede salir por su cuenta antes de empezar.
- Cada jugador escribe únicamente su propio informe, de una partida suya, contra otro anotado y con el torneo en juego. Los tiros van de 0 a 144 (las celdas del tablero grande) y los aciertos no superan los tiros. Cuando los dos informes coinciden en el ganador, quedan fijos. Con el torneo cerrado no entra ningún informe.
- `games/{a}/{b}` lo crea uno de los dos jugadores de esa partida, una sola vez (quien llega segundo no la pisa), con el torneo en juego, sin informes de esa partida y figurando él mismo en `playing` contra ese rival en la misma escritura. Cualquiera de los dos la borra.
- `playing/{uid}` lo escribe solo ese jugador, contra un rival cuya partida ya apunta a una sala. Para pasar a otro rival primero tiene que borrarlo: por eso no hay dos partidas a la vez. Borrarlo se puede siempre.
- Un torneo no puede crearse con `games` ni `playing`.

### Tests de torneos

- `StandingsTest` (JVM y web, sin Android): el orden de la tabla. Ganadas, duelo entre dos empatados, triple empate por ganadas entre ellos, precisión, empate total con puesto compartido y partidas sin jugar.
- `TournamentTrackerTest` (JVM y web): el resultado de una partida del torneo, sobre la sesión en línea de verdad con un transporte falso. Los dos informes con el mismo ganador y los tiros de cada uno; el informe decidido una sola vez al girar, al restaurar la pantalla final y al reabrir; abandono en batalla (derrota) y al ubicar la flota (pendiente); 5 minutos sin conexión (pendiente).
- `TournamentPlayTest` (instrumentado, contra el emulador): el que toca «Jugar» espera y el rival entra sin código; los dos tocan a la vez y terminan en la misma sala; cancelar la espera; no empezar una segunda partida mientras se juega otra; el informe escrito una sola vez y también al reabrir el torneo; el resultado de un torneo cerrado no suma.
- `TournamentServiceTest` y `TournamentRulesTest` (instrumentados, contra el emulador): crear y anotarse, código inexistente, torneo empezado, noveno jugador, salir y sacar, empezar con 2 y con 3, presencia, cerrar y borrar; las reglas de arriba, y los informes escritos directo en la base (dos iguales entran en la tabla, uno solo queda por confirmar, dos distintos no cuentan), y las reglas de `games` y `playing`, cada rechazo con su control positivo. Corren con `scripts/online-tests.sh`, junto con los del modo en línea.
- `BrowserTournamentTest` (web, contra el emulador): las acciones del torneo desde el navegador. Crear, anotarse, salir, sacar, empezar, cerrar y borrar; código inexistente, torneo empezado y completo; una liga de tres jugada entera hasta la tabla final; «Jugar» a la vez; una partida a la vez; recargar en la pantalla final; el informe pendiente escrito al reabrir; abandono en batalla y al ubicar la flota; un segundo dispositivo con la misma cuenta durante la batalla, también con el primero en segundo plano, y la limpieza cuando no queda nadie; presencia al cortarse la conexión. Corre con `scripts/web-online-tests.sh`.

## Puntos de integración

- `:engine` (las reglas y la computadora) y `:shared` (todo lo demás que no es pantalla) no dependen de Android: su código entra en `src/commonMain/kotlin`. `:ui` tiene las pantallas y los temas; `:app` es la aplicación de Android y `:web`, la del navegador.
- `BattleshipApp.kt` (`:ui`) registra las rutas `local_game`, `computer_game`, `nearby_game` y `online`; las partidas de un dispositivo y contra la computadora se juegan en `local_match`.
- `com.battleship.online` tiene, en `:app`, la configuración de Firebase (`OnlineFirebase`), la cuenta de Google (`GoogleAccount`) y la base sobre su SDK (`FirebaseBackend`); en `:web`, lo mismo sobre el SDK de JavaScript (`BrowserFirebase`, `BrowserAccount` y `BrowserDatabase`); y en `:shared`, las salas (`RoomService`) y el transporte (`RoomTransport`, que se conecta a `NearbySession` con `playInRoom`), y la partida abierta (`OnlineGames`). Los torneos están en `TournamentService`; la partida de un torneo es una partida en línea que `TournamentGames` sigue para anotar el resultado (`TournamentTracker`, `TournamentMatchStore`). Las pantallas del modo están en `ui/online/`. Las de ubicar la flota, batalla y fin que comparten los modos dos dispositivos y en línea están en `ui/remote/RemoteGame.kt`.
- Cada tema implementa `BattleshipTheme` desde su paquete en `ui/src/commonMain/kotlin/com/battleship/theme/`. Sus fuentes van en `ui/src/commonMain/composeResources/font/` y sus sonidos en `composeResources/files/`, con prefijo `naval_`, `minimal_`, `paper_` o `realistic_` para evitar colisiones. Cada paquete tiene su propio `CREDITS.md` y las licencias. Qué recibe para dibujar está en «Datos del barco que recibe un tema».
- `BattleBoard` usa posiciones de base cero (`row`, `column`) y toma las celdas de un proveedor. Las pantallas pueden usar `LocalBattleshipTheme` para renderizar la flota y los efectos, y `LocalFeedback` para reproducir los eventos según los ajustes del jugador. Arriba y a la izquierda están la proa vertical y la horizontal.
- El build incluye animaciones de Compose y soporte para fuentes descargadas y empaquetadas. Los sonidos cortos usan `SoundPool` en Android y Web Audio en el navegador.
- El botón del parlante (`SoundButton`), en el menú, al ubicar la flota y en la batalla, apaga y prende los sonidos con un toque, sin salir de la partida. Cambia el mismo «Sonido» de Ajustes, así que la elección queda guardada; la vibración no cambia.
- Abrí **Ajustes → Galería de temas** para revisar los estados del tablero, los cinco tipos de barco a flote, un barco hundido en cada orientación, la flota en ambas orientaciones y los cinco efectos.

### Datos del barco que recibe un tema

Una casilla con barco llega a `drawCell` como `CellContent.Ship`, con tres datos:

- `kind`: el tipo (`ShipKind`). El crucero y el submarino miden 3: solo el tipo los distingue.
- `orientation`: horizontal o vertical.
- `index`: el lugar en el barco, desde 0 en la proa (a la izquierda o arriba) hasta `kind.length - 1` en la popa. `part` da proa, medio o popa a partir de ese número.

| Casilla | Qué recibe el tema |
| --- | --- |
| Barco a la vista | `Ship` |
| Impacto en el tablero propio | `Hit(ship)`, con el barco que está debajo |
| Impacto en un barco rival a flote | `Hit(null)`: ningún dato del barco |
| Hundido, en el tablero propio o en el rival | `Sunk(ship)` |

`drawShip` dibuja un barco entero (el que se arrastra, los del muelle y los de la galería) y recibe `kind` y `orientation`.

### El tema Realista

Barcos de la Segunda Guerra Mundial vistos desde el aire, sobre un mar que se mueve detrás del tablero. Usa las letras de Naval; los efectos, los sonidos y la vibración son propios.

- Cada tipo de barco tiene cuatro imágenes: a flote y destruido, en horizontal y en vertical. Cada casilla dibuja su parte de la imagen.
- Las marcas de casilla también son imágenes (`realistic_mark_*`). El impacto, el agua fallada y el daño salen de fotos de la Segunda Guerra Mundial y de una fogata; el sonar y las marcas de lápiz graso están dibujados.
- Los efectos (`RealisticEffects.kt`) mueven cuatro fotos: una explosión, una columna de agua, fuego y humo. El agua es una columna de agua; el impacto, una explosión con fuego y humo; el hundido, una explosión mayor, humo y el mar que se cierra sobre el casco. El hundido termina transparente sobre el casco destruido de la casilla. El sonar es la pantalla verde de un ASDIC y la bomba, la sombra de un bombardero que suelta la bomba sobre la cruz.
- El mar queda quieto si Android tiene las animaciones desactivadas o si el navegador pide menos movimiento (`rememberReducedMotion`). Con menos movimiento, cada efecto es un cuadro quieto que se apaga en 900 ms.
- Los sonidos son grabaciones reales (`realistic_*.mp3`), con el volumen igualado. Son MP3 mono de 44,1 kHz:
  - Safari lee Ogg recién desde la versión 18.4, así que Ogg queda descartado. MP3 se reproduce en Android 8.0, Chrome, Firefox y Safari.
  - En Android 8.0, `SoundPool` corta sin aviso un sonido que decodificado pasa de 1 MB, unos 11 segundos en mono. El más largo dura 4,8 segundos.
  - A 96 kbps pesan unas 7 veces menos que en WAV mono de 16 bits.
- El origen y la licencia de cada imagen y cada grabación, cómo regenerarlas y las capturas están en `ui/src/commonMain/kotlin/com/battleship/theme/realistic/` (`CREDITS.md` y `capturas/`).

### Recursos de un tema

Cada tema declara sus letras en `fonts` y, si usa, sus imágenes en `images` (archivos de `composeResources/drawable/`, con el prefijo del tema). Los sonidos salen de `sound`. Lo que un tema no declara no se baja al elegirlo y puede aparecer tarde.

- **En Android** los recursos vienen dentro de la app y el cambio de tema es inmediato (`Host.loadTheme` es null).
- **En la web**, al abrir se bajan solo los del tema guardado. La app los espera hasta 15 segundos y, si no llegan, abre igual.
- **Al elegir otro tema en la web**, se bajan los suyos (`ThemeLoader.kt`). Mientras tanto la app sigue con el tema anterior y Ajustes avisa que está cargando. Si algo falla, queda el tema anterior y Ajustes pide volver a elegirlo.
