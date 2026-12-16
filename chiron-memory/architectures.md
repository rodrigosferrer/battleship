# architecture

How the system is put together — layers, boundaries, and how data flows.

## La lógica compartida con la web vive fuera de `:app`

- **What** — `:engine` (reglas y computadora) y `:shared` (sesión, protocolo, salas, torneos, campaña y guardados) son Kotlin Multiplatform para `jvm` y `wasmJs`. Las pantallas y los temas viven en `:ui`. `:app` es solo la aplicación de Android y `:web`, la del navegador: cada una tiene la implementación de cada pieza propia de la plataforma. Esas piezas son `Storage` (guardado), `OnlineDatabase` (base), `OnlineBackend.uid` (cuenta) y `GameClock` (reloj). Los temas se conectan por el contrato visual `BattleshipTheme`.
- **Why** — Android y la web juegan entre sí: reglas, mensajes y guardados tienen que existir una sola vez. Se descartó una app aparte en TypeScript porque cada cambio de reglas se haría dos veces. La aplicación queda en su propio módulo porque Android pide separarla del módulo multiplataforma.
- **Where** — `engine/build.gradle.kts`, `shared/build.gradle.kts`, `shared/src/commonMain/kotlin/com/battleship/`, `app/src/main/java/com/battleship/online/FirebaseBackend.kt` y `app/src/main/java/com/battleship/game/AndroidStores.kt`.
- **Learned** — 2026-12-15.
## Shared screens get every Android/web difference from Host, Feedback or Platform.kt

What: A screen in `:ui` never asks which platform it runs on. App-wide differences (saved data, menu modes, foreground/background, online setup, the Nearby screen) are fields of `Host`, read through `LocalHost`; sound and vibration are `LocalFeedback`; single functions (back, share, internet, clock) are `expect` declarations in `Platform.kt`. `MainActivity` and the web `Main.kt` each build one `Host`. A screen observes background through `LocalHost.current.lifecycle`: the activity on Android, the tab (`TabLifecycle`) on the web · Why: Android and web must show the same screens, and a platform check inside a screen would have to be repeated in every mode · Where: ui/src/commonMain/kotlin/com/battleship/Host.kt, Feedback.kt, Platform.kt; web/src/wasmJsMain/kotlin/com/battleship/web/Main.kt
## One browser tab owns each saved game through SavedGameOwner

What: A web mode calls `SavedGameOwner.own(name)` before it reads or writes its saved game, and tells the player when it returns false; `takenByAnotherTab(name)` asks without taking. Use one instance for the whole app, and the same name for modes that share a save · Why: all tabs share localStorage, so two tabs would overwrite the same game. Web Locks frees the game when the tab closes, reloads or crashes, which a flag in localStorage cannot do · Where: web/src/wasmJsMain/kotlin/com/battleship/web/SavedGameOwner.kt, README «Una partida, una pestaña» · Learned: Web Locks exists only on https and localhost; elsewhere `own` always returns true
