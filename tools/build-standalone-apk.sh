#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_DIR="$ROOT_DIR/app"
BUILD_DIR="$APP_DIR/build/standalone"
OUT_APK="$ROOT_DIR/Unique-Select-Notes-v2.6.3-test.apk"
KEYSTORE_DIR="$ROOT_DIR/keystore"
KEYSTORE="$KEYSTORE_DIR/notes-test.jks"
KEY_ALIAS="notes-test"
KEY_PASSWORD="usn-notes-test-263"
SDK_ROOT="${ANDROID_SDK_ROOT:-/tmp/notify-android-sdk}"

latest_tool() {
    local name="$1"
    find "$SDK_ROOT/build-tools" -type f -name "$name" -print 2>/dev/null | sort -V | tail -n 1
}

AAPT2="${AAPT2:-$(latest_tool aapt2)}"
D8="${D8:-$(latest_tool d8)}"
D8_JAVA_OPTS="${D8_JAVA_OPTS:--JXmx512M}"
ZIPALIGN="${ZIPALIGN:-$(latest_tool zipalign)}"
APKSIGNER="${APKSIGNER:-$(latest_tool apksigner)}"
ANDROID_JAR="${ANDROID_JAR:-$(find "$SDK_ROOT/platforms" -name android.jar -print 2>/dev/null | sort -V | tail -n 1)}"

for tool in "$AAPT2" "$D8" "$ZIPALIGN" "$APKSIGNER" "$ANDROID_JAR"; do
    if [[ -z "$tool" || ! -e "$tool" ]]; then
        echo "Android standalone build tool not found: $tool" >&2
        exit 1
    fi
done

mkdir -p "$BUILD_DIR/gen" "$BUILD_DIR/classes" "$BUILD_DIR/dex" "$KEYSTORE_DIR"
rm -f "$BUILD_DIR/compiled_res.zip" "$BUILD_DIR/unaligned.apk" "$BUILD_DIR/aligned.apk" "$BUILD_DIR/dex/classes.dex" "$OUT_APK"

LIB_JARS=("$APP_DIR/libs/commons-compress-1.21.jar" "$APP_DIR/libs/commons-io-2.16.1.jar")
for jar in "${LIB_JARS[@]}"; do
    if [[ ! -f "$jar" ]]; then echo "Required standalone library is missing: $jar" >&2; exit 1; fi
done
CLASSPATH="$ANDROID_JAR"
for jar in "${LIB_JARS[@]}"; do CLASSPATH="$CLASSPATH:$jar"; done

echo "=== Building Unique Select Notes 2.6.3 with the HMR standalone toolchain ==="
echo "AAPT2: $AAPT2"
echo "D8: $D8"
echo "Android API: $ANDROID_JAR"

"$AAPT2" compile --dir "$APP_DIR/src/main/res" -o "$BUILD_DIR/compiled_res.zip"
"$AAPT2" link -I "$ANDROID_JAR" "$BUILD_DIR/compiled_res.zip" \
    --manifest "$APP_DIR/src/main/AndroidManifest.xml" \
    -o "$BUILD_DIR/unaligned.apk" \
    --java "$BUILD_DIR/gen" \
    -A "$APP_DIR/src/main/assets" \
    --auto-add-overlay

mapfile -t JAVA_SOURCES < <(find "$APP_DIR/src/main/java/com/unique/select/notes" -maxdepth 1 -type f -name '*.java' -print | sort)
mapfile -t CLASS_FILES < <(find "$BUILD_DIR/classes" -type f -name '*.class' -print)
if [[ ${#JAVA_SOURCES[@]} -eq 0 ]]; then echo "No Java WebView shell sources were found." >&2; exit 1; fi

javac -source 8 -target 8 -encoding UTF-8 -cp "$CLASSPATH:$BUILD_DIR/gen" \
    -d "$BUILD_DIR/classes" "${JAVA_SOURCES[@]}" "$BUILD_DIR/gen/com/unique/select/notes/R.java"
mapfile -t CLASS_FILES < <(find "$BUILD_DIR/classes" -type f -name '*.class' -print)
"$D8" "$D8_JAVA_OPTS" --lib "$ANDROID_JAR" --output "$BUILD_DIR/dex" --min-api 26 \
    "${CLASS_FILES[@]}" "${LIB_JARS[@]}"

(cd "$BUILD_DIR/dex" && zip -u "$BUILD_DIR/unaligned.apk" classes.dex)
"$ZIPALIGN" -p -f 4 "$BUILD_DIR/unaligned.apk" "$BUILD_DIR/aligned.apk"

if [[ ! -f "$KEYSTORE" ]]; then
    keytool -genkeypair -noprompt -keystore "$KEYSTORE" -alias "$KEY_ALIAS" \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -storepass "$KEY_PASSWORD" -keypass "$KEY_PASSWORD" \
        -dname "CN=Unique Select Notes Test, OU=Unique Select, O=Unique Select, L=Global, ST=Global, C=US"
fi

"$APKSIGNER" sign --ks "$KEYSTORE" --ks-pass "pass:$KEY_PASSWORD" \
    --key-pass "pass:$KEY_PASSWORD" --ks-key-alias "$KEY_ALIAS" \
    --out "$OUT_APK" "$BUILD_DIR/aligned.apk"
"$APKSIGNER" verify --verbose "$OUT_APK"
echo "=== APK ready: $OUT_APK ==="
