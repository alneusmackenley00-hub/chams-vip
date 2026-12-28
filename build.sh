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
    -d "$OUT/classes" @"$OUT/sources.txt"

echo "==> d8 split (stub classes.dex + packed core dex)"
rm -rf "$OUT/dex" "$OUT/dex_real" "$OUT/stubcls" "$OUT/realcls"
mkdir -p "$OUT/dex" "$OUT/dex_real" "$OUT/stubcls" "$OUT/realcls"
python3 - <<'PY'
import os, shutil
cls = "build/classes"
stub = "build/stubcls"
real = "build/realcls"
for root, _, files in os.walk(cls):
    for f in files:
        if not f.endswith(".class"):
            continue
        src = os.path.join(root, f)
        rel = os.path.relpath(src, cls)
        top = rel.split(os.sep)
        is_stub = len(top) == 3 and top[0] == "chams" and top[1] == "VIP" and (
            top[2] == "ChamsApp.class" or top[2].startswith("ChamsApp$"))
        base = stub if is_stub else real
        d = os.path.join(base, os.path.dirname(rel))
        os.makedirs(d, exist_ok=True)
        shutil.copyfile(src, os.path.join(base, rel))
PY
find "$OUT/stubcls" -name '*.class' > "$OUT/stub_classes.txt"
"$D8" --min-api 24 --lib "$SDK_JAR" --output "$OUT/dex" @"$OUT/stub_classes.txt" 2>&1 | tail -3
find "$OUT/realcls" -name '*.class' > "$OUT/real_classes.txt"
"$D8" --min-api 24 --lib "$SDK_JAR" --output "$OUT/dex_real" \
    "$ROOT/libs/classes.jar" "$ROOT/libs/provider.jar" @"$OUT/real_classes.txt" 2>&1 | tail -3

echo "==> package"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
( cd "$OUT/dex" && zip -q -j "$OUT/unsigned.apk" classes.dex )

echo "==> native shield (single lib/arm64-v8a/libchams.so with encrypted dex inside)"
mkdir -p "$OUT/libroot/lib/arm64-v8a"
python3 native/gen.py
"$BIN/clang" --target=aarch64-linux-android24 -shared -nostdlib -fPIC -O2 -ffreestanding \
    -fno-asynchronous-unwind-tables -fno-stack-protector -Wl,--build-id=none \
    -Wl,-z,max-page-size=4096 -s \
    -o "$OUT/libroot/lib/arm64-v8a/libchams.so" native/shield.c
python3 - <<'PY'
import os, struct
dex = open("build/dex_real/classes.dex", "rb").read()
MASK = (1 << 64) - 1
st = 0x7d3a91c4e2b85f61 ^ 0x1f4c8a2d9e6037b5
def nxt(x):
    x = (x ^ (x >> 12)) & MASK
    x = (x ^ ((x << 25) & MASK)) & MASK
    x = (x ^ (x >> 27)) & MASK
    return x, (x * 2685821657736338717) & MASK
out = bytearray()
for i in range(0, len(dex), 8):
    st, v = nxt(st)
    for k, b in enumerate(dex[i:i + 8]):
        out.append(b ^ ((v >> (k * 8)) & 0xff))
sh = "build/libroot/lib/arm64-v8a/libchams.so"
with open(sh, "ab") as f:
    f.write(bytes(out))
    f.write(struct.pack("<Q", len(out)))
    f.write(b"CHAMS_SHIELD_V24")
PY
( cd "$OUT/libroot" && zip -q -r "$OUT/unsigned.apk" lib )

echo "==> sign"
if [ ! -f "$ROOT/debug.ks" ]; then
    keytool -genkeypair -keystore "$ROOT/debug.ks" -alias key0 -keyalg RSA -keysize 2048 \
        -validity 10000 -storepass android -keypass android -dname "CN=CHAMS VIP" >/dev/null 2>&1
fi
"$APKSIGNER" sign --ks "$ROOT/debug.ks" --ks-pass pass:android --key-pass pass:android \
    --out "$ROOT/CHAMSVIP.apk" "$OUT/unsigned.apk"
"$APKSIGNER" verify "$ROOT/CHAMSVIP.apk"
echo "OK -> $ROOT/CHAMSVIP.apk"
