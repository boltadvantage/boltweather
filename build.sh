#!/bin/bash
# Builds BoltWeather. "./build.sh" makes a debug APK; "./build.sh release" makes the signed release APK.
# The release key lives outside the repo (~/.android/boltweather-release.jks) and its password in the
# macOS Keychain (service "boltweather-release-keystore").
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p out
if [ "${1:-debug}" = "release" ]; then
  export BOLTWEATHER_KEYSTORE="${BOLTWEATHER_KEYSTORE:-$HOME/.android/boltweather-release.jks}"
  export BOLTWEATHER_KEYSTORE_PASSWORD="${BOLTWEATHER_KEYSTORE_PASSWORD:-$(security find-generic-password -s boltweather-release-keystore -w)}"
  ./gradlew :app:assembleRelease --console=plain -q
  cp app/build/outputs/apk/release/app-release.apk out/BoltWeather.apk
else
  ./gradlew :app:assembleDebug --console=plain -q
  cp app/build/outputs/apk/debug/app-debug.apk out/BoltWeather-debug.apk
fi
ls -lh out
