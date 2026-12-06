#!/usr/bin/env bash
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true ]]
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
[[ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" == 35 ]]
./gradlew :core:assembleDebugAndroidTest :study:assembleDebugAndroidTest --no-daemon --no-configuration-cache
# Disposable CI emulator only. Never provision a PIN on a personal device.
pin=638294
adb shell locksettings set-pin "$pin" >/dev/null
trap 'adb shell locksettings clear --old "$pin" >/dev/null 2>&1 || true' EXIT
adb shell svc power stayon true
adb shell input keyevent KEYCODE_SLEEP
sleep 1
adb shell input keyevent KEYCODE_WAKEUP
sleep 1
adb shell input keyevent KEYCODE_MENU
size=$(adb shell wm size | tr -d '\r' | sed -nE 's/^Physical size: ([0-9]+)x([0-9]+)$/\1 \2/p')
read -r width height <<< "$size"
adb shell input swipe "$((width / 2))" "$((height * 85 / 100))" "$((width / 2))" "$((height / 4))" 350
adb shell input text "$pin"
adb shell input keyevent KEYCODE_ENTER
sleep 2
adb shell locksettings verify --old "$pin" >/dev/null
./gradlew :core:createDebugAndroidTestCoverageReport --no-daemon --no-configuration-cache --stacktrace
./gradlew :study:createDebugAndroidTestCoverageReport --no-daemon --no-configuration-cache --stacktrace
