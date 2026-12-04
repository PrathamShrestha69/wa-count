#!/usr/bin/env bash
# Builds WA Count into build/wa-count.apk without Gradle.
# Needs: ANDROID_HOME (SDK with build-tools, platforms/android-35 and an NDK),
#        Rust with the aarch64-linux-android target, and JDK 17.
# Optional: BUILD_DIR (output folder), KEYSTORE (defaults to the Android debug key).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
native() { cygpath -m "$1" 2>/dev/null || echo "$1"; }   # Windows path when on Git Bash
unix() { cygpath -u "$1" 2>/dev/null || echo "$1"; }

SDK="$(unix "${ANDROID_HOME:?set ANDROID_HOME to your Android SDK}")"
BT="$SDK/build-tools/$(ls "$SDK/build-tools" | sort -V | tail -1)"
NDK="$SDK/ndk/$(ls "$SDK/ndk" | sort -V | tail -1)"
NDK_BIN="$(ls -d "$NDK"/toolchains/llvm/prebuilt/*/bin | head -1)"
JAR="$SDK/platforms/android-35/android.jar"
OUT="$(unix "${BUILD_DIR:-$ROOT/build}")"
KS="$(unix "${KEYSTORE:-$HOME/.android/debug.keystore}")"

EXT=""; BAT=""; CLANG_EXT=""
if [[ -e "$BT/aapt2.exe" ]]; then EXT=".exe"; BAT=".bat"; CLANG_EXT=".cmd"; fi

echo "== Rust core (arm64)"
export CARGO_TARGET_DIR="$(native "${CARGO_TARGET_DIR:-$OUT/cargo}")"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$(native "$NDK_BIN/aarch64-linux-android26-clang$CLANG_EXT")"
cargo build --release --target aarch64-linux-android --manifest-path "$(native "$ROOT/rust/Cargo.toml")"
SO="$(unix "$CARGO_TARGET_DIR")/aarch64-linux-android/release/libwanotify.so"

rm -rf "$OUT/gen" "$OUT/classes" "$OUT/stage" "$OUT"/*.apk "$OUT/res.zip"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/stage/lib/arm64-v8a"

echo "== Resources"
"$BT/aapt2$EXT" compile --dir "$(native "$ROOT/android/res")" -o "$(native "$OUT/res.zip")"
"$BT/aapt2$EXT" link -I "$(native "$JAR")" \
  --manifest "$(native "$ROOT/android/AndroidManifest.xml")" \
  --java "$(native "$OUT/gen")" \
  -o "$(native "$OUT/unsigned.apk")" "$(native "$OUT/res.zip")"

echo "== Java glue"
mapfile -t SOURCES < <(find "$ROOT/android/java" "$OUT/gen" -name '*.java' | while read -r f; do native "$f"; done)
javac --release 11 -encoding UTF-8 -Xlint:-options -classpath "$(native "$JAR")" -d "$(native "$OUT/classes")" "${SOURCES[@]}"
mapfile -t CLASSES < <(find "$OUT/classes" -name '*.class' | while read -r f; do native "$f"; done)
"$BT/d8$BAT" --release --min-api 26 --lib "$(native "$JAR")" --output "$(native "$OUT/stage")" "${CLASSES[@]}"

echo "== Package"
cp "$SO" "$OUT/stage/lib/arm64-v8a/libwanotify.so"
(cd "$OUT/stage" && "$BT/aapt$EXT" add "$(native "$OUT/unsigned.apk")" classes.dex lib/arm64-v8a/libwanotify.so >/dev/null)
"$BT/zipalign$EXT" -f -p 4 "$(native "$OUT/unsigned.apk")" "$(native "$OUT/aligned.apk")"

if [[ ! -f "$KS" ]]; then
  mkdir -p "$(dirname "$KS")"
  keytool -genkeypair -keystore "$(native "$KS")" -storepass android -alias androiddebugkey \
    -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
fi
"$BT/apksigner$BAT" sign --ks "$(native "$KS")" --ks-pass pass:android --key-pass pass:android \
  --out "$(native "$OUT/wa-count.apk")" "$(native "$OUT/aligned.apk")"

echo "== Built $OUT/wa-count.apk"
