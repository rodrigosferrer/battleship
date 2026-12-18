#!/usr/bin/env bash
# Arma el APK de release firmado y lo publica como una Release de GitHub (ver «Publicar una versión»
# en README.md). La web baja siempre el de la última Release.
#
#   scripts/publish-apk.sh            # arma, revisa y publica
#   scripts/publish-apk.sh --dry-run  # arma y revisa todo, sin publicar
#
# Requiere el Android SDK en ANDROID_HOME o en local.properties, y gh con la sesión iniciada (gh auth login).
set -euo pipefail
cd "$(dirname "$0")/.."

fail() { echo "No se publicó nada. $1" >&2; exit 1; }

# La web usa este repositorio y este nombre de archivo en APK_URL (Screens.kt).
repo=rodrigosferrer/battleship
file=naval-battle.apk

[[ $# -eq 0 || "$*" == --dry-run ]] || fail "Uso: scripts/publish-apk.sh [--dry-run]"

[[ -f app/google-services.json ]] ||
  fail "Falta app/google-services.json: sin ese archivo, el APK no tiene modo en línea. Ver «Configurar el proyecto real» en README.md."
[[ -z "$(git status --porcelain)" ]] || fail "Hay cambios sin commitear. El APK tiene que salir de un commit."
commit=$(git rev-parse HEAD)
[[ -n "$(git branch -r --contains "$commit")" ]] || fail "El commit $commit no está en GitHub. Subilo con git push."

# Cada Release lleva su versionCode en la etiqueta: android-1, android-2, …
code=$(sed -n 's/^ *versionCode = \([0-9]*\)$/\1/p' app/build.gradle.kts)
name=$(sed -n 's/^ *versionName = "\(.*\)"$/\1/p' app/build.gradle.kts)
[[ -n "$code" && -n "$name" ]] || fail "No se pudo leer versionCode o versionName de app/build.gradle.kts."
tags=$(gh release list --repo "$repo" --limit 1000 --exclude-drafts --json tagName --jq '.[].tagName') ||
  fail "No se pudieron leer las versiones publicadas en GitHub. ¿Iniciaste sesión con gh auth login?"
last=$(sed -n 's/^android-\([0-9]*\)$/\1/p' <<<"$tags" | sort -n | tail -1)
[[ "$code" -gt "${last:-0}" ]] ||
  fail "El versionCode $code ya se publicó o es menor que el último publicado ($last). Subilo en app/build.gradle.kts."

./gradlew -q :app:requireReleaseSigning ||
  fail "Faltan los datos de firma o el keystore. Ver «Generar el APK firmado» en README.md."
./gradlew :app:assembleRelease || fail "No se pudo armar el APK."

apk=app/build/outputs/$file
cp app/build/outputs/apk/release/app-release.apk "$apk"
sdk=${ANDROID_HOME:-$(sed -n 's/^sdk\.dir=//p' local.properties)}
"$sdk/build-tools/36.0.0/apksigner" verify --print-certs "$apk" || fail "La firma del APK no es válida."
echo "$file: versión $name, versionCode $code, commit $commit."
echo "El SHA-1 y el SHA-256 de arriba tienen que estar en Firebase: sin ellos, el ingreso con Google falla."

if [[ "${1:-}" == --dry-run ]]; then
  echo "Prueba terminada: no se publicó nada."
  exit
fi
gh release create "android-$code" "$apk" --repo "$repo" --target "$commit" --latest \
  --title "Naval Battle $name ($code)" --notes "Android 8.0+"
