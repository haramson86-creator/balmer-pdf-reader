#!/bin/sh
# Publica una versión nueva:  sh release.sh 2.3 "Qué cambió"
set -e
cd "$(dirname "$0")"
[ -n "$1" ] && [ -n "$2" ] || { echo 'Uso: sh release.sh <versión> "<cambios>"'; exit 1; }
. ./version.properties
CODE=$((versionCode + 1))
printf 'versionCode=%s\nversionName=%s\n' "$CODE" "$1" > version.properties
sh build.sh
git add -A
git commit -m "Versión $1"
git push origin main
gh release create "v$CODE" BalmerPDFReader.apk --title "Versión $1" --notes "$2"
