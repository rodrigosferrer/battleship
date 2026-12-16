#!/usr/bin/env bash
# Arma la app web de producción y la publica en Firebase Hosting (ver «Publicar la web» en README.md).
#
#   scripts/publish-web.sh <id-del-proyecto>
#
# Publica solo el sitio; las reglas de la base se publican aparte. Requiere firebase-tools, con la
# sesión iniciada (firebase login).
set -euo pipefail
cd "$(dirname "$0")/.."

fail() { echo "No se publicó nada. $1" >&2; exit 1; }

project="${1:-}"
[[ -n "$project" ]] || fail "Falta el ID del proyecto de Firebase: scripts/publish-web.sh <id-del-proyecto>"
# «default» es el alias de demo-battleship en .firebaserc.
[[ "$project" != demo-battleship && "$project" != default ]] ||
  fail "demo-battleship es el proyecto de demostración de los emuladores. Indicá el ID de tu proyecto real."
[[ -f web/firebase-config.json ]] ||
  fail "Falta web/firebase-config.json, con los datos de la app web. Ver «Publicar la web» en README.md."

./gradlew :web:wasmJsBrowserDistribution
firebase deploy --only hosting --project "$project"
