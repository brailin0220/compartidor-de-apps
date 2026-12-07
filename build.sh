#!/bin/bash
# Build Mi Compartidor de Apps (unsigned APK) with the Android SDK command-line tools.
# Set ANDROID_SDK to your SDK root (with platforms/android-34 and build-tools/34.0.0)
# and JAVA_HOME to a JDK 17+. Signing is intentionally NOT part of this public
# build: sign the APK with your own keystore if you want to distribute it.
set -e
cd "$(dirname "$0")"
ANDROID_SDK="${ANDROID_SDK:-$HOME/Android/Sdk}"
export PATH="$JAVA_HOME/bin:$ANDROID_SDK/build-tools/34.0.0:$PATH"
ANDROID_JAR="$ANDROID_SDK/platforms/android-34/android.jar"
rm -rf build && mkdir -p build/gen build/classes build/dex
aapt2 compile --dir res -o build/compiled.zip
aapt2 link -o build/base.apk -I "$ANDROID_JAR" --manifest AndroidManifest.xml -R build/compiled.zip --java build/gen --auto-add-overlay
javac -source 8 -target 8 -encoding UTF-8 -bootclasspath "$ANDROID_JAR" -cp "$ANDROID_JAR" -d build/classes $(find src build/gen -name "*.java")
d8 --output build/dex --lib "$ANDROID_JAR" $(find build/classes -name "*.class")
cp build/base.apk build/app.apk
zip -q -j build/app.apk build/dex/classes.dex
zipalign -f 4 build/app.apk MiCompartidorDeApps-unsigned.apk
echo "BUILD OK: MiCompartidorDeApps-unsigned.apk"
