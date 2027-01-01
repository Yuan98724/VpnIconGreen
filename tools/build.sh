#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
variant=${1:-debug}
src=app/src/main
pkg=io/github/yuan98724/vpnicongreen
case "$variant" in
  test)
    mkdir -p build/test
    javac --release 8 -encoding UTF-8 -d build/test "$src/java/$pkg/Rules.java" "$src/java/$pkg/BarOptions.java" app/src/test/java/*.java
    exec java -ea -cp build/test io.github.yuan98724.vpnicongreen.RuleTest
    ;;
  release)
    key=${VPNICON_KEYSTORE:?Set VPNICON_KEYSTORE to the release keystore path}
    pass="file:${VPNICON_PASSWORD_FILE:?Set VPNICON_PASSWORD_FILE to a local file path}"
    aliasName=${VPNICON_ALIAS:-vpnicon}
    ;;
  debug|device)
    key=.gradle/vpnicon-debug.p12
    pass=pass:android
    aliasName=androiddebugkey
    if [[ ! -f "$key" ]]; then
      mkdir -p .gradle
      keytool -genkeypair -keystore "$key" -storepass android -alias "$aliasName" \
        -keyalg RSA -keysize 2048 -validity 3650 -dname "CN=Android Debug,O=Android,C=US"
    fi
    ;;
  *) echo 'Use debug, release, test or device' >&2; exit 2 ;;
esac
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Set ANDROID_HOME}}
bt="$sdk/build-tools/${BUILD_TOOLS:-36.0.0}"
android="$sdk/platforms/${ANDROID_PLATFORM:-android-37.0}/android.jar"
api=build/dependencies/api-82.jar
mkdir -p build/dependencies
if [[ ! -f "$api" ]]; then
  curl -fLSs --retry 2 --max-time 60 https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar -o "$api.tmp"
  mv "$api.tmp" "$api"
fi
echo "f48c635f1c7469fdec0e00ad2ea0b7a6b2f5b55065784a35b7ca3a84615e8e25  $api" | shasum -a 256 -c -
out="build/$variant"
rm -rf "$out"
mkdir -p "$out"/{classes,gen,dex}
flags=()
if [[ "$variant" != release ]]; then flags+=(--debug-mode); fi
sources=("$src/java/$pkg/"*.java)
if [[ "$variant" == device ]]; then
  sources+=(app/src/deviceTest/java/*.java)
  "$bt/aapt2" compile --dir app/src/deviceTest/res -o "$out/fixture.zip"
  flags+=("$out/fixture.zip")
  sed '/<\/application>/i\
        <activity android:name=".DeviceTestActivity" android:exported="true" />' "$src/AndroidManifest.xml" > "$out/AndroidManifest.xml"
else
  cp "$src/AndroidManifest.xml" "$out/"
fi
"$bt/aapt2" compile --dir "$src/res" -o "$out/resources.zip"
"$bt/aapt2" link -o "$out/base.apk" --manifest "$out/AndroidManifest.xml" \
  --min-sdk-version 26 --target-sdk-version 37 -I "$android" -A "$src/assets" \
  --java "$out/gen" ${flags[@]+"${flags[@]}"} "$out/resources.zip"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$android:$bt/core-lambda-stubs.jar" \
  -classpath "$api" -d "$out/classes" "$out/gen/$pkg/R.java" "${sources[@]}"
jar cf "$out/app.jar" -C "$out/classes" .
"$bt/d8" --min-api 26 --lib "$android" --classpath "$api" --output "$out/dex" "$out/app.jar"
zip -qj "$out/base.apk" "$out/dex/classes.dex"
"$bt/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
apk="$out/VpnIconGreen-2.1-os4-$variant.apk"
"$bt/apksigner" sign --ks "$key" --ks-key-alias "$aliasName" --ks-pass "$pass" \
  --out "$apk" "$out/aligned.apk"
"$bt/apksigner" verify --verbose --print-certs "$apk"
echo "$apk"
