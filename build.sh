#!/bin/sh
# Builds out/lights.apk. No Gradle: just the Android SDK and a JDK.
#   ANDROID_HOME   the SDK, with build-tools 36.0.0 and platform android-36
#   KEYSTORE, KEYSTORE_PASS   your signing key; without them a throwaway test key is made
set -e
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-$HOME/Library/Android/sdk}; T=$SDK/build-tools/36.0.0; A=$SDK/platforms/android-36/android.jar
if [ -z "$KEYSTORE" ]; then
  KEYSTORE=test.keystore; KEYSTORE_PASS=testtest
  [ -f $KEYSTORE ] || keytool -genkeypair -keystore $KEYSTORE -storepass $KEYSTORE_PASS -alias test -keyalg RSA -validity 10000 -dname CN=test
fi
export KEYSTORE_PASS
rm -rf out; mkdir -p out/cls
"$T/aapt2" compile --dir res -o out/res.zip
"$T/aapt2" link -o out/u.apk -I "$A" --manifest AndroidManifest.xml -A assets out/res.zip
# Sorted, so that the order of the classes does not depend on the file system.
javac -encoding UTF-8 -nowarn -Xlint:-options -source 11 -target 11 -classpath "$A" -d out/cls $(find src -name '*.java' | LC_ALL=C sort)
"$T/d8" --release --min-api 26 --lib "$A" --output out $(find out/cls -name '*.class')
# Fixed date and no extra fields, so that the same source always gives the same APK (reproducible builds).
(cd out && touch -t 198001010000 classes.dex && chmod 644 classes.dex && zip -q -X u.apk classes.dex)
"$T/zipalign" -f 4 out/u.apk out/a.apk
# v2/v3 only and the zip left as it is, so that F-Droid can copy this signature onto its own build.
"$T/apksigner" sign --v1-signing-enabled false --alignment-preserved true --ks "$KEYSTORE" --ks-pass env:KEYSTORE_PASS --out out/lights.apk out/a.apk
ls -l out/lights.apk
