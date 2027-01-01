#!/bin/bash
# Builds TV-Plus from the original APK.  Usage: ./build.sh tv|phone|phone-lite     (see docs/BUILDING.md)
#   tv       televisions and boxes, 32 and 64 bit      phone  phones of the last years, 64 bit      phone-lite  older phones
set -e -o pipefail
KIND=${1:?usage: build.sh tv|phone|phone-lite}
case $KIND in tv) ABIS=arm64-v8a,armeabi-v7a; UI=tv;; phone) ABIS=arm64-v8a; UI=phone;; phone-lite) ABIS=armeabi-v7a; UI=phone;; *) echo "tv, phone or phone-lite?"; exit 1;; esac
cd "$(dirname "$0")"; P=$(pwd -W 2>/dev/null || pwd)
[ -f local.env ] && . ./local.env
: "${ANDROID_SDK:?set ANDROID_SDK in local.env}" "${APKTOOL_JAR:?}" "${R8_JAR:?}" "${DEX2JAR_LIB:?}" "${LIBS:?run scripts/tools.sh again}" "${KEYSTORE:?}" "${KEYSTORE_PASS_FILE:?}"
APK=${ORIGINAL_APK:-$P/vendor/original.apk}; [ -f "$APK" ] || { echo "original app not found: $APK"; exit 1; }
BT=$ANDROID_SDK/build-tools/34.0.0; AJ=$ANDROID_SDK/platforms/android-34/android.jar; X=; case "$(uname)" in MINGW*|MSYS*) X=.exe; SEP=';';; *) SEP=:;; esac
export MSYS_NO_PATHCONV=1
B=${BUILD_DIR:-$P/build}; W=$B/$KIND; A=$W/app; mkdir -p "$W"; rm -rf "$W"/{cls,dex,r,src}; mkdir -p "$W"/{cls,dex}
fail(){ grep -E -A3 'error|rror:|^W:|Exception|Traceback' "$1" | head -30; tail -3 "$1"; exit 1; }

# 1. decode the original once per kind, make the classes readable for javac
if ! [ "$B/libs.jar" -nt "$APK" ]; then
  java -Xmx4g -cp "$DEX2JAR_LIB/*" com.googlecode.dex2jar.tools.Dex2jarCmd -f -n -o "$B/raw.jar" "$APK" > "$B/dex2jar.log" 2>&1 || fail "$B/dex2jar.log"
  python scripts/lift.py "$B/raw.jar" "$B/app.jar" && python scripts/libs.py "$LIBS" "$B/app.jar" "$B/libs.jar"
fi
if [ -z "$ONLY_CODE" ]; then   # ONLY_CODE=1 repeats steps 3 and 4 after a change in src
rm -rf "$A" "$W/base.apk"; java -jar "$APKTOOL_JAR" d -f -o "$A" "$APK" > "$W/decode.log" 2>&1 || fail "$W/decode.log"

# 2. change it
STEPS="patch restyle rename"; [ $UI = phone ] && STEPS="$STEPS phone"
for s in $STEPS fixes brand; do python scripts/$s.py "$A" > "$W/$s.log" 2>&1 || fail "$W/$s.log"; done
python scripts/slim.py "$A" $ABIS > "$W/slim.log" 2>&1 || fail "$W/slim.log"
mkdir -p "$A/assets"; cp -r assets/tvplus "$A/assets/"
# where the update button looks (docs/UPDATES.md)
printf '{"api":"%s","repo":"%s","token":"%s","file":"TV-Plus-%s.apk","base":"%s"}\n' "${UPDATE_API:-https://api.github.com/}" "$UPDATE_REPO" "$UPDATE_TOKEN" $KIND "$(cat BASE)" > "$A/assets/tvplus/update.json"
fi

# 3. compile the screens; the phone replaces the TV files of the same name
cp -r src/tv "$W/src"; [ $UI = phone ] && { rm -f "$W"/src/com/tvplus/ui/{Back,Hero,Open}.java; cp -r src/phone/. "$W/src/"; }
python scripts/genr.py "$A/res/values/public.xml" "$W/r"
javac -nowarn -encoding UTF-8 -source 8 -target 8 -bootclasspath "$AJ$SEP$BT/core-lambda-stubs.jar" -cp "$B/app.jar$SEP$B/libs.jar" -d "$W/cls" "$W/r/R.java" $(find "$W/src" -name '*.java') > "$W/javac.log" 2>&1 || fail "$W/javac.log"
rm -rf "$W/cls/com/tvplus/gen"; (cd "$W/cls" && jar cf ../new.jar .)
java -cp "$R8_JAR" com.android.tools.r8.D8 --release --min-api 24 --lib "$AJ" --classpath "$B/app.jar" --output "$W/dex" "$W/new.jar" "$B/libs.jar" > "$W/d8.log" 2>&1 || fail "$W/d8.log"

# 4. pack and sign
[ -f "$W/base.apk" ] || java -jar "$APKTOOL_JAR" b "$A" -o "$W/base.apk" > "$W/pack.log" 2>&1 || fail "$W/pack.log"
# the new classes take the next free number behind the original's
n=$(($(ls -d "$A"/smali* | wc -l)+1)); mv "$W/dex/classes.dex" "$W/dex/classes$n.dex"; (cd "$W/dex" && jar uf ../base.apk classes$n.dex)
"$BT/zipalign$X" -f -p 4 "$W/base.apk" "$W/aligned.apk"
OUT=$B/TV-Plus-$KIND.apk
java -jar "$BT/lib/apksigner.jar" sign --ks "$KEYSTORE" --ks-pass "file:$KEYSTORE_PASS_FILE" --out "$OUT" "$W/aligned.apk"
java -jar "$BT/lib/apksigner.jar" verify "$OUT" > "$W/verify.log" 2>&1 || fail "$W/verify.log"
ls -la "$OUT"
