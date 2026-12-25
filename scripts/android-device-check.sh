#!/usr/bin/env bash
set -euo pipefail
cd android
bash ./gradlew connectedDebugAndroidTest assembleRelease
apk=app/build/outputs/apk/release/app-release-unsigned.apk
signed="${RUNNER_TEMP:-/tmp}/vidange-smoke.apk"
build_tools="${ANDROID_HOME}/build-tools/36.0.0"
keystore="${RUNNER_TEMP:-/tmp}/vidange-smoke.jks"
keytool -genkeypair -keystore "$keystore" -alias smoke -keyalg RSA -keysize 2048 -validity 1 -storepass android -keypass android -dname "CN=Android CI Smoke"
"$build_tools/apksigner" sign --ks "$keystore" --ks-key-alias smoke --ks-pass pass:android --key-pass pass:android --out "$signed" "$apk"
trap 'rm -f "$keystore" "$signed"' EXIT
adb uninstall com.vidangereminder.app || true
adb install "$signed"
adb shell am start -W -n com.vidangereminder.app/.MainActivity
adb shell pidof com.vidangereminder.app
