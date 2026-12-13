#!/usr/bin/env bash
# Manual debug build without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner
set -euo pipefail
PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"; cd "$PROJECT_DIR"
if ! command -v javac >/dev/null; then export JAVA_HOME="$HOME/tools/jdk-17.0.21.1+2"; export PATH="$JAVA_HOME/bin:$PATH"; fi
ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/sdk}"
BUILD_TOOLS="$ANDROID_HOME/build-tools/35.0.0"
PLATFORM_JAR="$ANDROID_HOME/platforms/android-35/android.jar"
# Blocklist ships as text in the repo; compress it for the APK asset.
if [ -f app/src/main/assets/blocklist.txt ]; then gzip -9 -c app/src/main/assets/blocklist.txt > app/src/main/assets/blocklist.txt.gz; fi
BUILD_DIR="$PROJECT_DIR/build/manual"
rm -rf "$BUILD_DIR"; mkdir -p "$BUILD_DIR/gen" "$BUILD_DIR/classes" "$BUILD_DIR/dex" "$BUILD_DIR/assets"
cp app/src/main/assets/blocklist.txt.gz "$BUILD_DIR/assets/"
"$BUILD_TOOLS/aapt2" compile --dir app/src/main/res -o "$BUILD_DIR/compiled.zip"
"$BUILD_TOOLS/aapt2" link -o "$BUILD_DIR/app.unaligned.apk" \
  --manifest app/src/main/AndroidManifest.xml -I "$PLATFORM_JAR" \
  --java "$BUILD_DIR/gen" --min-sdk-version 29 --target-sdk-version 35 \
  --version-code 5 --version-name 0.1.4 --auto-add-overlay \
  -A "$BUILD_DIR/assets" "$BUILD_DIR/compiled.zip"
find app/src/main/java "$BUILD_DIR/gen" -name '*.java' > "$BUILD_DIR/sources.txt"
javac -encoding UTF-8 -source 17 -target 17 -cp "$PLATFORM_JAR" -d "$BUILD_DIR/classes" @"$BUILD_DIR/sources.txt"
"$BUILD_TOOLS/d8" --lib "$PLATFORM_JAR" --min-api 29 --output "$BUILD_DIR/dex" $(find "$BUILD_DIR/classes" -name '*.class')
cd "$BUILD_DIR" && zip -q app.unaligned.apk -j dex/classes.dex && cd "$PROJECT_DIR"
"$BUILD_TOOLS/zipalign" -f 4 "$BUILD_DIR/app.unaligned.apk" "$BUILD_DIR/app.aligned.apk"
KEYSTORE="$PROJECT_DIR/.debug.keystore"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android \
    -alias hisndebug -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Hisn Debug,O=Abdulrhman" >/dev/null 2>&1
fi
"$BUILD_TOOLS/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android \
  --key-pass pass:android --out "$PROJECT_DIR/Hisn-0.1.4-debug.apk" "$BUILD_DIR/app.aligned.apk"
"$BUILD_TOOLS/apksigner" verify --verbose "$PROJECT_DIR/Hisn-0.1.4-debug.apk"
ls -lh "$PROJECT_DIR/Hisn-0.1.4-debug.apk"
sha256sum "$PROJECT_DIR/Hisn-0.1.4-debug.apk"
