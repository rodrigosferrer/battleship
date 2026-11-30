#!/usr/bin/env bash
# Pruebas del modo en línea contra el Firebase Local Emulator Suite.
#
# Levanta los emuladores de Auth y Realtime Database (proyecto demo-battleship, con las reglas de
# database.rules.json), corre las pruebas instrumentadas de com.battleship.online en el dispositivo
# o emulador de Android conectado y apaga los emuladores al terminar.
#
# Requisitos: firebase-tools (npm i -g firebase-tools), Java 21 y un dispositivo en adb. Si hay
# varios, elegí uno con ANDROID_SERIAL=emulator-5554. Los argumentos extra van a Gradle.
#
# El dispositivo llega a los emuladores por `adb reverse` (127.0.0.1 en el dispositivo es la
# máquina). No usar 10.0.2.2: el emulador de Database anuncia 127.0.0.1 como su host y el SDK
# reconecta ahí, así que sin `adb reverse` una reconexión no vuelve nunca.
set -euo pipefail
cd "$(dirname "$0")/.."

adb=(adb)
if [[ -n "${ANDROID_SERIAL:-}" ]]; then adb+=(-s "$ANDROID_SERIAL"); fi
"${adb[@]}" reverse tcp:9099 tcp:9099
"${adb[@]}" reverse tcp:9000 tcp:9000

gradle="./gradlew :app:connectedDebugAndroidTest"
gradle+=" -Pandroid.testInstrumentationRunnerArguments.package=com.battleship.online"
gradle+=" -Pandroid.testInstrumentationRunnerArguments.firebaseEmulatorHost=127.0.0.1"
for arg in "$@"; do gradle+=" $(printf '%q' "$arg")"; done

exec firebase emulators:exec --project demo-battleship --only auth,database "$gradle"
