#!/data/user/0/ai.antigem/files/usr/bin/bash
# Build CHAMS VIP apk with aapt2 + javac + d8 + apksigner (no gradle).
set -e
cd "$(dirname "$0")"

SDK_JAR="${ANDROID_JAR:-$TMPDIR/opencode/android28.jar}"
BIN="$PREFIX/bin"
AAPT2="$BIN/aapt2"
D8="$BIN/d8"
APKSIGNER="$BIN/apksigner"

ROOT="$(pwd)"
SRC="$ROOT/app/src/main"
OUT="$ROOT/build"
GEN="$ROOT/gen"
rm -rf "$OUT" "$GEN"
mkdir -p "$OUT/classes" "$OUT/dex" "$GEN"

echo "==> aapt2 compile"
"$AAPT2" compile --dir "$SRC/res" -o "$OUT/res.zip"

echo "==> aapt2 link"
"$AAPT2" link -o "$OUT/base.apk" \
    -I "$SDK_JAR" \
    --manifest "$SRC/AndroidManifest.xml" \
    -R "$OUT/res.zip" \
    -A "$SRC/assets" \
    --java "$GEN" \
    --min-sdk-version 24 \
    --target-sdk-version 28 \
    --auto-add-overlay

echo "==> javac"
find "$SRC/java" -name '*.java' > "$OUT/sources.txt"
find "$GEN" -name '*.java' >> "$OUT/sources.txt"
javac -nowarn -encoding UTF-8 -source 8 -target 8 \
    -classpath "$SDK_JAR:$ROOT/libs/classes.jar:$ROOT/libs/provider.jar" \
    -d "$OUT/classes" @"$OUT/sources.txt" 2>&1 | grep -v 'bootstrap classpath' || true

echo "==> d8"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$D8" --min-api 24 --lib "$SDK_JAR" --output "$OUT/dex" \
    "$ROOT/libs/classes.jar" "$ROOT/libs/provider.jar" @"$OUT/classes.txt" 2>&1 | tail -3

echo "==> package"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
( cd "$OUT/dex" && zip -q -j "$OUT/unsigned.apk" classes.dex )

echo "==> sign"
if [ ! -f "$ROOT/debug.ks" ]; then
    keytool -genkeypair -keystore "$ROOT/debug.ks" -alias key0 -keyalg RSA -keysize 2048 \
        -validity 10000 -storepass android -keypass android -dname "CN=CHAMS VIP" >/dev/null 2>&1
fi
"$APKSIGNER" sign --ks "$ROOT/debug.ks" --ks-pass pass:android --key-pass pass:android \
    --out "$ROOT/CHAMSVIP.apk" "$OUT/unsigned.apk"
"$APKSIGNER" verify "$ROOT/CHAMSVIP.apk"
echo "OK -> $ROOT/CHAMSVIP.apk"
