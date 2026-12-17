#!/usr/bin/env bash
# Použití: JDK=/cesta/k/jdk-21 ./build.sh /cesta/k/paper-serveru
# Server musí být Paper 1.21.10 a aspoň jednou spuštěný, bere se z něj složka libraries.
set -euo pipefail
cd "$(dirname "$0")"
server="${1:?Zadej složku Paper serveru}"
bin="${JDK:?Nastav JDK na složku JDK 21}/bin"
version=1.3.0
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=';';; *) sep=':';; esac
libs="$(find "$server/libraries" -name '*.jar' | tr '\n' "$sep")"
work="$(mktemp -d ./build-XXXXXX)"
trap 'rm -rf -- "${work:?}"' EXIT
mkdir "$work/out" "$work/tool"
(cd "$work/out" && "$bin/jar" xf ../../original/SchoolUHC-1.1.0.jar)
"$bin/javac" -encoding UTF-8 -proc:none -cp "$libs" -d "$work/tool" tool/Patch.java
"$bin/java" -cp "$work/tool$sep$libs" Patch "$work/out/cz/school/uhc/UhcPlugin.class"
"$bin/javac" --release 17 -nowarn -proc:none -encoding UTF-8 -cp "$libs$sep$work/out" -d "$work/out" src/cz/school/uhc/*.java
sed -i "s/version: '1.1.0'/version: '$version'/; s#usage: .*#usage: /uhc join red|blue, leave, status, rules, team <zpráva>. Pořadatel - prepare, clean, setspawn red|blue, start, stop#" "$work/out/plugin.yml"
cat config-pridavek.yml >> "$work/out/config.yml"
mkdir -p dist
"$bin/jar" cfm "dist/SchoolUHC-$version.jar" "$work/out/META-INF/MANIFEST.MF" -C "$work/out" cz -C "$work/out" plugin.yml -C "$work/out" config.yml
echo "Hotovo: dist/SchoolUHC-$version.jar"
