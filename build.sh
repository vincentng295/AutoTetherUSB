#!/usr/bin/env bash
# Usage: ./build.sh [version]   (e.g. ./build.sh v1.2.0)
# Requires: JDK 17+, zip, and d8 (Android build-tools) or dalvik-exchange.
set -euo pipefail
cd "$(dirname "$0")"
OUT=build
rm -rf "$OUT"
mkdir -p "$OUT"/{stubs,classes,tests,module}

javac -nowarn --release 8 -d "$OUT/stubs" $(find stubs -name '*.java')
javac -Xlint:-options --release 8 -encoding UTF-8 -cp "$OUT/stubs" -d "$OUT/classes" $(find src -name '*.java')

javac -Xlint:-options --release 8 -encoding UTF-8 -cp "$OUT/classes" -d "$OUT/tests" tests/*.java
java -cp "$OUT/classes:$OUT/tests" io.github.autotetherusb.Tests

D8=${D8:-$(command -v d8 || true)}
if [ -z "$D8" ] && [ -n "${ANDROID_HOME:-}" ]; then
  D8=$(find "$ANDROID_HOME/build-tools" -maxdepth 2 -name d8 | sort -V | tail -n 1)
fi
if [ -n "$D8" ]; then
  "$D8" --release --min-api 29 --classpath "$OUT/stubs" \
    --output "$OUT/module/autotetherusb.jar" $(find "$OUT/classes" -name '*.class')
elif command -v dalvik-exchange >/dev/null; then
  dalvik-exchange --dex --min-sdk-version=26 --output="$PWD/$OUT/module/autotetherusb.jar" "$OUT/classes"
else
  echo "d8 not found (set ANDROID_HOME or D8)" >&2
  exit 1
fi

cp -R module/. "$OUT/module/"
VERSION=${1:-$(sed -n 's/^version=//p' module/module.prop)}
if ! [[ $VERSION =~ ^v([0-9]+)\.([0-9]+)\.([0-9]+)$ ]]; then
  echo "Version must have the form vX.Y.Z" >&2
  exit 1
fi
CODE=$((BASH_REMATCH[1] * 10000 + BASH_REMATCH[2] * 100 + BASH_REMATCH[3]))
sed -i "s/^version=.*/version=$VERSION/; s/^versionCode=.*/versionCode=$CODE/" "$OUT/module/module.prop"

(cd "$OUT/module" && zip -qr9 "../AutoTetherUSB-$VERSION.zip" .)
echo "-> $OUT/AutoTetherUSB-$VERSION.zip"
