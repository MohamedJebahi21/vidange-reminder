#!/usr/bin/env bash
set -euo pipefail
cd android
bash ./gradlew connectedDebugAndroidTest assembleRelease
apk=app/build/outputs/apk/release/app-release-unsigned.apk
signed="${RUNNER_TEMP:-/tmp}/vidange-smoke.apk"
build_tools="${ANDROID_HOME}/build-tools/36.0.0"
"$build_tools/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --key-pass pass:android --out "$signed" "$apk"
adb uninstall com.vidangereminder.app || true
adb install "$signed"
adb shell am start -W -n com.vidangereminder.app/.MainActivity
adb shell pidof com.vidangereminder.app
