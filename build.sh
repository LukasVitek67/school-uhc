#!/usr/bin/env bash
# Použití: JDK=/cesta/k/jdk-21 ./build.sh /cesta/k/paper-serveru
# Server musí být Paper 1.21.10 a aspoň jednou spuštěný, bere se z něj složka libraries.
set -euo pipefail
cd "$(dirname "$0")"
server="${1:?Zadej složku Paper serveru}"
bin="${JDK:?Nastav JDK na složku JDK 21}/bin"
version="$(sed -n "s/^version: '\(.*\)'.*/\1/p" resources/plugin.yml)"
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=';';; *) sep=':';; esac
libs="$(find "$server/libraries" -name '*.jar' | tr '\n' "$sep")"
work="$(mktemp -d ./build-XXXXXX)"
trap 'rm -rf -- "${work:?}"' EXIT
"$bin/javac" --release 17 -nowarn -proc:none -encoding UTF-8 -cp "$libs" -d "$work" src/cz/school/uhc/*.java
mkdir -p dist
"$bin/jar" cf "dist/SchoolUHC-$version.jar" -C "$work" cz -C resources plugin.yml -C resources config.yml
echo "Hotovo: dist/SchoolUHC-$version.jar"
