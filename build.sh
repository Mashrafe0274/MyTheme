#!/usr/bin/env bash
# Build My Theme APK without Gradle.
# Needs: JDK 17 + Android SDK platform 34 + build-tools 34.0.0
# Locally they live in ../step-counter-app/tools. On GitHub Actions preinstalled.
set -euo pipefail
cd "$(dirname "$0")"
if [ -d tools/jdk17 ]; then export JAVA_HOME="$PWD/tools/jdk17"; fi
if [ -d tools/android-sdk ]; then export ANDROID_HOME="$PWD/tools/android-sdk"; fi
if [ ! -d "${JAVA_HOME:-/nonexistent}" ] && [ -d ../step-counter-app/tools/jdk17 ]; then
  export JAVA_HOME="$PWD/../step-counter-app/tools/jdk17"
fi
if [ ! -d "${ANDROID_HOME:-/nonexistent}" ] && [ -d ../step-counter-app/tools/android-sdk ]; then
  export ANDROID_HOME="$PWD/../step-counter-app/tools/android-sdk"
fi
: "${JAVA_HOME:?Set JAVA_HOME to a JDK 17}"
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK}"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$ANDROID_HOME/build-tools/34.0.0"
PLATFORM="$ANDROID_HOME/platforms/android-34/android.jar"
OUT=build
rm -rf "$OUT"; mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"
echo "== aapt2 compile/link =="
find app/src/main/res -type f > "$OUT/res-files.txt"
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$PLATFORM" \
  --manifest app/src/main/AndroidManifest.xml --java "$OUT/gen" -A app/src/main/assets \
  --min-sdk-version 26 --target-sdk-version 34 "$OUT/res.zip"
echo "== javac =="
find app/src/main/java "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -encoding UTF-8 -source 11 -target 11 -classpath "$PLATFORM" -d "$OUT/classes" @"$OUT/sources.txt"
echo "== d8 =="
find "$OUT/classes" -name '*.class' -print0 > "$OUT/classes.list"
mapfile -d '' CLASS_FILES < "$OUT/classes.list"
[ "${#CLASS_FILES[@]}" -gt 0 ] || { echo "ERROR: no .class files"; exit 1; }
"$BT/d8" --lib "$PLATFORM" --min-api 26 --output "$OUT/dex" "${CLASS_FILES[@]}"
echo "== package =="
shopt -s nullglob; DEX_FILES=( "$OUT"/dex/classes*.dex ); shopt -u nullglob
[ "${#DEX_FILES[@]}" -gt 0 ] || { echo "ERROR: d8 produced no dex"; exit 1; }
echo "dex files: ${DEX_FILES[*]##*/}"
cp "$OUT/unsigned.apk" "$OUT/app.apk"
( cd "$OUT/dex" && zip -q ../app.apk classes*.dex )
APK_ENTRIES="$(jar tf "$OUT/app.apk")"
for d in "${DEX_FILES[@]}"; do
  grep -qx "${d##*/}" <<<"$APK_ENTRIES" || { echo "ERROR: ${d##*/} missing from APK"; exit 1; }
done
echo "== sign (existing keystore only — signature continuity) =="
# debug.keystore is LOCAL ONLY (gitignored, never committed).
# Same key = installed copies can update. Never silently swap keys.
KS=debug.keystore
if [ ! -f "$KS" ]; then
  if [ "${ALLOW_NEW_KEYSTORE:-0}" != "1" ]; then
    echo "ERROR: $KS missing. Refusing to generate a new signing key." >&2
    echo "  Restore the original keystore, or ALLOW_NEW_KEYSTORE=1 for a deliberate reset." >&2
    exit 1
  fi
  keytool -genkeypair -keystore "$KS" -alias androiddebugkey \
    -storepass android -keypass android -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=My Theme,C=BD"
fi
"$BT/zipalign" -f 4 "$OUT/app.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --out MyTheme.apk "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose MyTheme.apk | head -5
EXPECTED_CERT_SHA256="5842a70123769e1045091176882e08611f2b77881854b0c8bf3864c7c1dfe0dc"
ACTUAL_CERT_SHA256="$("$BT/apksigner" verify --print-certs MyTheme.apk | sed -n 's/^Signer #1 certificate SHA-256 digest: //p' | head -1)"
echo "signer SHA-256: $ACTUAL_CERT_SHA256"
if [ -n "$EXPECTED_CERT_SHA256" ] && [ "${ALLOW_NEW_KEYSTORE:-0}" != "1" ] && [ "$ACTUAL_CERT_SHA256" != "$EXPECTED_CERT_SHA256" ]; then
  echo "ERROR: signer certificate changed! expected $EXPECTED_CERT_SHA256 actual $ACTUAL_CERT_SHA256" >&2
  exit 1
fi
ls -lh MyTheme.apk
echo "APK: $PWD/MyTheme.apk"
