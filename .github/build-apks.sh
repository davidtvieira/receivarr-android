#!/bin/sh
# Builds the APKs that release.yml and dev.yml publish, with their SHA256SUMS: for each app the normal one
# (any phone or TV) and a smaller one for each processor.
# Usage: build-apks.sh <name> [ending]   e.g. "receivarr -0.1.1-beta" makes receivarr-tv-0.1.1-beta.apk
# The processor goes before "tv" and "mobile": 0.1.0-beta updates to the first file that starts with "receivarr-tv".
set -e
for abi in arm64-v8a armeabi-v7a x86_64 ""; do # the normal one last, so that it stays in build/outputs
  ./gradlew assembleRelease ${abi:+-Preceivarr.abi=$abi}
  for app in tv mobile; do
    cp "$app/build/outputs/apk/release/$app-release.apk" "$1${abi:+-$abi}-$app$2.apk"
  done
done
sha256sum "$1"-*.apk > SHA256SUMS
