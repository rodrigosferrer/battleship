# architecture

How the system is put together — layers, boundaries, and how data flows.

## La lógica compartida con la web vive fuera de `:app`

- **What** — `:engine` (reglas y computadora) y `:shared` (sesión, protocolo, salas, torneos, campaña y guardados) son Kotlin Multiplatform para `jvm` y `wasmJs`. `:app` es solo la aplicación de Android: pantallas, temas y la implementación de cada pieza propia de la plataforma. Esas piezas son `Storage` (guardado), `OnlineDatabase` (base), `OnlineBackend.uid` (cuenta) y `GameClock` (reloj). Los temas se conectan por el contrato visual `BattleshipTheme`.
- **Why** — Android y la web juegan entre sí: reglas, mensajes y guardados tienen que existir una sola vez. Se descartó una app aparte en TypeScript porque cada cambio de reglas se haría dos veces. La aplicación queda en su propio módulo porque Android pide separarla del módulo multiplataforma.
- **Where** — `engine/build.gradle.kts`, `shared/build.gradle.kts`, `shared/src/commonMain/kotlin/com/battleship/`, `app/src/main/java/com/battleship/online/FirebaseBackend.kt` y `app/src/main/java/com/battleship/game/AndroidStores.kt`.
- **Learned** — 2026-12-15.
