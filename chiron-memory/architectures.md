# architecture

How the system is put together — layers, boundaries, and how data flows.

## El motor y los temas tienen límites de integración propios

- **What** — `:engine` es Kotlin/JVM. `:app` adapta sus futuros estados de juego al contrato visual `BattleshipTheme`.
- **Why** — Las reglas y las implementaciones visuales evolucionan en ramas paralelas sin introducir dependencias de Android en el motor.
- **Where** — `engine/build.gradle.kts` y `app/src/main/java/com/battleship/theme/BattleshipTheme.kt`.
- **Learned** — 2026-11-27.
