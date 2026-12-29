#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
ROOT="$PWD"
TOOLS="$HOME/workspace/ak-check/tools"
export JAVA_HOME="$TOOLS/jdk"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$TOOLS/sdk/build-tools/android-14"
ANDROID_JAR="$TOOLS/sdk/platforms/android-34/android.jar"
OUT="$ROOT/build"
rm -rf "$OUT"; mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/res" "$OUT/gen"
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/res/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$ANDROID_JAR" \
  --manifest app/src/main/AndroidManifest.xml "$OUT/res/res.zip" \
  -A app/src/main/assets --java "$OUT/gen" \
  --min-sdk-version 26 --target-sdk-version 34 \
  --version-code 3 --version-name 1.2
find app/src/main/java -name '*.java' > "$OUT/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -cp "$ANDROID_JAR" -d "$OUT/classes" @"$OUT/sources.txt"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
cp "$OUT/unsigned.apk" "$OUT/aligned-input.apk"
(cd "$OUT" && zip -q -j aligned-input.apk dex/classes*.dex)
"$BT/zipalign" -f 4 "$OUT/aligned-input.apk" "$OUT/aligned.apk"
# keystore lives outside build/ so updates keep the same signature
KS="$ROOT/debug.keystore"
if [ ! -f "$KS" ] && [ -f "$OUT/debug.keystore" ]; then cp "$OUT/debug.keystore" "$KS"; fi
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass memoryram -keypass memoryram \
    -alias memoryram-debug -keyalg RSA -keysize 2048 -validity 3650 \
    -dname "CN=Memory RAM Debug, O=Kazaba"
fi
mkdir -p "$HOME/workspace/your_files"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:memoryram --key-pass pass:memoryram \
  --out "$HOME/workspace/your_files/memory-ram-categories-v1.2.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose "$HOME/workspace/your_files/memory-ram-categories-v1.2.apk"
"$BT/aapt2" dump badging "$HOME/workspace/your_files/memory-ram-categories-v1.2.apk" | head -5
cp "$HOME/workspace/your_files/memory-ram-categories-v1.2.apk" "$HOME/workspace/your_files/memory-ram-categories.apk"
ls -lh "$HOME/workspace/your_files/memory-ram-categories-v1.2.apk"
