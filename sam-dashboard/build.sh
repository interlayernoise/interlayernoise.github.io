#!/usr/bin/env bash
# Builds sam-dashboard.apk using only Android SDK command-line tools:
#   aapt + javac + d8 + zipalign + apksigner   (no Gradle, no AndroidX)
# Target: Android 2.3.3 Gingerbread (API 10), compiled against the API 10 android.jar.
#
# Environment:
#   ANDROID_HOME   Android SDK root (default: $ANDROID_SDK_ROOT or ~/android-sdk)
#   BUILD_TOOLS_VERSION  (default: 34.0.0)
#   BC_SRC_DIR     optional folder that already contains the 3 BouncyCastle 1.77 jars
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
BUILD="$ROOT/build"
ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/android-sdk}}"
BUILD_TOOLS_VERSION="${BUILD_TOOLS_VERSION:-34.0.0}"
BT="$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION"
PLATFORM_JAR="$ANDROID_HOME/platforms/android-10/android.jar"

if [ ! -f "$PLATFORM_JAR" ]; then
    echo "ERROR: android-10 platform not found: $PLATFORM_JAR" >&2
    echo "Run: sdkmanager \"platforms;android-10\" \"build-tools;$BUILD_TOOLS_VERSION\"" >&2
    exit 1
fi
for tool in aapt d8 zipalign apksigner; do
    if [ ! -x "$BT/$tool" ]; then
        echo "ERROR: missing build tool: $BT/$tool" >&2
        exit 1
    fi
done

if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
    export PATH="$JAVA_HOME/bin:$PATH"
    JAVAC="$JAVA_HOME/bin/javac"
    JAR="$JAVA_HOME/bin/jar"
    KEYTOOL="$JAVA_HOME/bin/keytool"
else
    JAVAC="$(command -v javac)"
    JAR="$(command -v jar)"
    KEYTOOL="$(command -v keytool)"
fi

BC_DIR="$BUILD/bc"
BC_JAR="$BC_DIR/sam-bc.jar"
BC_FILES="bcprov-jdk15to18-1.77.jar bcutil-jdk15to18-1.77.jar bctls-jdk15to18-1.77.jar"
BC_MIRROR="https://maven-central.storage-download.googleapis.com/maven2/org/bouncycastle"

mkdir -p "$BC_DIR" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"

# ---------------------------------------------------------------------------
# 1) BouncyCastle 1.77 (bcprov + bcutil + bctls) repackaged as sam.bc.*
# ---------------------------------------------------------------------------
if [ ! -f "$BC_JAR" ]; then
    SRC_ARGS=""
    for f in $BC_FILES; do
        if [ -n "${BC_SRC_DIR:-}" ] && [ -f "$BC_SRC_DIR/$f" ]; then
            cp "$BC_SRC_DIR/$f" "$BC_DIR/$f"
        elif [ ! -f "$BC_DIR/$f" ]; then
            artifact="${f%%-*}"          # bcprov | bcutil | bctls
            ver="$(echo "$f" | sed -E 's/^[a-z]+-jdk15to18-([0-9.]+)\.jar$/\1/')"
            url="https://repo1.maven.org/maven2/org/bouncycastle/$artifact-jdk15to18/$ver/$f"
            mirror="$BC_MIRROR/$artifact-jdk15to18/$ver/$f"
            echo "Downloading $f ..."
            curl -fsSL --retry 3 --retry-delay 2 -o "$BC_DIR/$f" "$url" \
                || curl -fsSL --retry 3 --retry-delay 2 -o "$BC_DIR/$f" "$mirror"
        fi
        SRC_ARGS="$SRC_ARGS $BC_DIR/$f"
    done
    python3 "$ROOT/tools/relocate_bc.py" "$BC_JAR" $SRC_ARGS
fi

# ---------------------------------------------------------------------------
# 2) aapt: compile resources + generate R.java
# ---------------------------------------------------------------------------
rm -rf "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"

"$BT/aapt" package -f -m \
    -J "$BUILD/gen" \
    -M "$ROOT/AndroidManifest.xml" \
    -S "$ROOT/res" \
    -I "$PLATFORM_JAR" \
    -F "$BUILD/resources.apk" \
    --min-sdk-version 10 --target-sdk-version 10

# ---------------------------------------------------------------------------
# 3) javac against the API 10 android.jar (so no newer API can slip in)
# ---------------------------------------------------------------------------
find "$ROOT/src" "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
"$JAVAC" -encoding UTF-8 -source 8 -target 8 -Xlint:-options \
    -bootclasspath "$PLATFORM_JAR" \
    -classpath "$BC_JAR" \
    -d "$BUILD/classes" @"$BUILD/sources.txt"

# ---------------------------------------------------------------------------
# 4) d8 -> classes.dex (dex 035, min-api 10)
# ---------------------------------------------------------------------------
"$JAR" cf "$BUILD/app-classes.jar" -C "$BUILD/classes" .
"$BT/d8" --min-api 10 --lib "$PLATFORM_JAR" --output "$BUILD/dex" \
    "$BUILD/app-classes.jar" "$BC_JAR"

# ---------------------------------------------------------------------------
# 5) add classes.dex to the resource APK
# ---------------------------------------------------------------------------
cp "$BUILD/resources.apk" "$BUILD/unaligned.apk"
(cd "$BUILD/dex" && "$BT/aapt" add "$BUILD/unaligned.apk" classes.dex > /dev/null)

# ---------------------------------------------------------------------------
# 6) zipalign + sign (v1 JAR signature only: Android 2.3 understands v1)
# ---------------------------------------------------------------------------
"$BT/zipalign" -f -p 4 "$BUILD/unaligned.apk" "$BUILD/aligned.apk"

KS="$ROOT/keystore/sam-dashboard.p12"
if [ ! -f "$KS" ]; then
    mkdir -p "$ROOT/keystore"
    "$KEYTOOL" -genkeypair -keystore "$KS" -storetype PKCS12 \
        -alias samdashboard -storepass samdashboard -keypass samdashboard \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=sam dashboard, O=interlayernoise, C=KR"
fi

"$BT/apksigner" sign \
    --ks "$KS" --ks-type PKCS12 \
    --ks-key-alias samdashboard \
    --ks-pass pass:samdashboard --key-pass pass:samdashboard \
    --v1-signing-enabled true --v2-signing-enabled false --v3-signing-enabled false \
    --out "$BUILD/sam-dashboard.apk" "$BUILD/aligned.apk"

"$BT/apksigner" verify --verbose "$BUILD/sam-dashboard.apk"
echo "BUILT: $BUILD/sam-dashboard.apk"
ls -la "$BUILD/sam-dashboard.apk"
