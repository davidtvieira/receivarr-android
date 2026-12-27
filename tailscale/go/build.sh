#!/bin/sh
# Builds ../tailnet/tailnet.aar (needs Go and the Android NDK). Run before building the apps.
# amd64 is for emulators: only debug builds keep it.
set -e
cd "$(dirname "$0")"
export PATH="$PATH:/usr/local/go/bin:$HOME/go/bin"
export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-$(ls -d "$ANDROID_HOME"/ndk/* | tail -1)}"
go install golang.org/x/mobile/cmd/gomobile golang.org/x/mobile/cmd/gobind
gomobile bind -target="${TAILNET_ABIS:-android/arm64,android/arm,android/amd64}" -androidapi 26 \
    -ldflags="-s -w -checklinkname=0" -o ../tailnet/tailnet.aar .
