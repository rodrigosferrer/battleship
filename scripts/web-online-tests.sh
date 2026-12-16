#!/usr/bin/env bash
# Pruebas de la conexión en línea de la web contra el Firebase Local Emulator Suite.
#
# Levanta los emuladores de Auth y Realtime Database (proyecto demo-battleship, con las reglas de
# database.rules.json), corre las pruebas de :web en Chrome sin ventana, incluidas las de
# com.battleship.web.emulator, y apaga los emuladores al terminar.
#
# Requisitos: firebase-tools (npm i -g firebase-tools), Java 21 y Chrome. Los argumentos extra van
# a Gradle.
set -euo pipefail
cd "$(dirname "$0")/.."

gradle="./gradlew :web:wasmJsBrowserTest -Pbattleship.firebaseEmulator=127.0.0.1"
for arg in "$@"; do gradle+=" $(printf '%q' "$arg")"; done

exec firebase emulators:exec --project demo-battleship --only auth,database "$gradle"
