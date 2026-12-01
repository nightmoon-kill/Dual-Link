#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

: "${ANDROID_SDK_ROOT:?Set ANDROID_SDK_ROOT to the Android SDK directory}"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to NDK r27 or newer}"
APISDK="${ANDROID_PLATFORM_JAR:-$ANDROID_SDK_ROOT/platforms/android-35/android.jar}"
TOOLS="${ANDROID_BUILD_TOOLS:-$ANDROID_SDK_ROOT/build-tools/35.0.0}"
CMAKE="${CMAKE:-cmake}"
OUT="${DUALLINK_BUILD_DIR:-$PWD/build}"
mkdir -p "$OUT"
OUT="$(cd "$OUT" && pwd)"
JAVA_SOURCES=()
while IFS= read -r -d '' path; do JAVA_SOURCES+=("$path"); done < <(find src/main/java -name '*.java' -print0)
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/apk/lib/arm64-v8a" "$OUT/apk/assets"

"$CMAKE" -S native -B "$OUT/native" \
    -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 \
    -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON -DCMAKE_POLICY_VERSION_MINIMUM=3.5 \
    -DCMAKE_BUILD_TYPE=Release
"$CMAKE" --build "$OUT/native" --parallel "${DUALLINK_JOBS:-8}" --target duallink duallink_nds

"$TOOLS/aapt2" compile --dir src/main/res -o "$OUT/resources.zip"
"$TOOLS/aapt2" link -I "$APISDK" --manifest src/main/AndroidManifest.xml     --java "$OUT/generated" -o "$OUT/unsigned.apk" "$OUT/resources.zip"
JAVA_SOURCES+=("$OUT/generated/com/nakpaaiyaa/duallink/R.java")

if [[ -n ${ECJ_JAR:-} ]]; then
    java -jar "$ECJ_JAR" -nowarn -1.8 -encoding UTF-8 -proc:none \
        -classpath "$APISDK" -d "$OUT/classes" "${JAVA_SOURCES[@]}"
else
    javac --release 8 -encoding UTF-8 -classpath "$APISDK" -d "$OUT/classes" "${JAVA_SOURCES[@]}"
fi
jar cf "$OUT/classes.jar" -C "$OUT/classes" . 2>/dev/null || (
    cd "$OUT/classes"
    zip -q -r "$OUT/classes.jar" .
)
"$TOOLS/d8" --min-api 26 --lib "$APISDK" --output "$OUT/dex" "$OUT/classes.jar"


cp "$OUT/dex/classes.dex" "$OUT/apk/"
cp "$OUT/native/libduallink.so" "$OUT/native/libduallink_nds.so" "$OUT/apk/lib/arm64-v8a/"
strip_tool="$(find "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt" -path '*/bin/llvm-strip' -print -quit)"
"$strip_tool" --strip-unneeded "$OUT/apk/lib/arm64-v8a/libduallink.so"
"$strip_tool" --strip-unneeded "$OUT/apk/lib/arm64-v8a/libduallink_nds.so"
cp melonDS/LICENSE "$OUT/apk/assets/melonDS-LICENSE.txt"
cp mgba/LICENSE "$OUT/apk/assets/mGBA-LICENSE.txt"
cp THIRD_PARTY.md "$OUT/apk/assets/THIRD_PARTY.md"
(cd "$OUT/apk" && zip -q -r -0 "$OUT/unsigned.apk" classes.dex lib assets)
"$TOOLS/zipalign" -P 16 -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

KEYSTORE="${DUALLINK_KEYSTORE:-$OUT/debug.keystore}"
if [[ ! -f "$KEYSTORE" ]]; then
    if [[ -n ${DUALLINK_KEYSTORE:-} ]]; then
        printf 'Keystore not found: %s\n' "$KEYSTORE" >&2
        exit 1
    fi
    keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android \
        -alias androiddebugkey -dname 'CN=Dual Link Test, O=NakPaaiYaa' -keyalg RSA -keysize 2048 -validity 10000
fi
export DUALLINK_STORE_PASS="${DUALLINK_STORE_PASS:-android}"
export DUALLINK_KEY_PASS="${DUALLINK_KEY_PASS:-$DUALLINK_STORE_PASS}"
APK="$OUT/Dual-Link-0.2.3-NDS-Preview-ARM64.apk"
"$TOOLS/apksigner" sign --ks "$KEYSTORE" --ks-key-alias "${DUALLINK_KEY_ALIAS:-androiddebugkey}" \
    --ks-pass env:DUALLINK_STORE_PASS --key-pass env:DUALLINK_KEY_PASS --out "$APK" "$OUT/aligned.apk"
"$TOOLS/apksigner" verify --verbose "$APK"
"$TOOLS/zipalign" -c -P 16 4 "$APK"
printf '%s\n' "$APK"
