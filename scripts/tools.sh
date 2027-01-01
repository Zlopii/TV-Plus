#!/bin/bash
# TV-Plus · Built by Zlopii
# Fetches the build tools into .tools and writes local.env. Needs Java 17+, Python 3 with Pillow, curl and unzip.
set -e
cd "$(dirname "$0")/.."; P=$(pwd -W 2>/dev/null || pwd); T=.tools; mkdir -p $T/sdk/build-tools $T/sdk/platforms $T/dl
case "$(uname)" in MINGW*|MSYS*) OS=windows;; Darwin) OS=macosx;; *) OS=linux;; esac
get(){ [ -s "$2" ] || { curl -fsSL -o "$2.part" "$1" && mv "$2.part" "$2"; }; }
G=https://dl.google.com/android/repository
get https://github.com/iBotPeaches/Apktool/releases/download/v3.0.3/apktool_3.0.3.jar $T/apktool.jar
get https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.9.35/r8-8.9.35.jar $T/r8.jar
get https://github.com/pxb1988/dex2jar/releases/download/v2.4/dex-tools-v2.4.zip $T/dl/d2j.zip
get $G/build-tools_r34-$OS.zip $T/dl/bt.zip
get $G/platform-34-ext7_r03.zip $T/dl/platform.zip
# two small libraries the new screens use (scripts/libs.py)
mkdir -p $T/lib
get https://dl.google.com/dl/android/maven2/androidx/leanback/leanback/1.0.0/leanback-1.0.0.aar $T/lib/leanback-1.0.0.aar
get https://repo1.maven.org/maven2/com/squareup/picasso/picasso/2.71828/picasso-2.71828.aar $T/lib/picasso-2.71828.aar
[ -d $T/d2j ] || unzip -qo $T/dl/d2j.zip -d $T/d2j
[ -d $T/sdk/build-tools/34.0.0 ] || { unzip -qo $T/dl/bt.zip -d $T/x && mv $T/x/* $T/sdk/build-tools/34.0.0; }
[ -d $T/sdk/platforms/android-34 ] || { rm -rf $T/x; unzip -qo $T/dl/platform.zip -d $T/x && mv $T/x/* $T/sdk/platforms/android-34; }
rm -rf $T/x
[ -f local.env ] || cat > local.env <<X
ANDROID_SDK=$P/$T/sdk
APKTOOL_JAR=$P/$T/apktool.jar
R8_JAR=$P/$T/r8.jar
DEX2JAR_LIB=$P/$T/d2j/dex-tools-v2.4/lib
LIBS=$P/$T/lib
KEYSTORE=$P/keystore/tvplus.jks
KEYSTORE_PASS_FILE=$P/keystore/password.txt
X
echo "tools ready"
