#!/usr/bin/env bash
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true ]]
python3 tools/ci/test_worker_coverage.py
# Only the single disposable CI emulator may be targeted.
mapfile -t devices < <(adb devices | awk '$2 == "device" { print $1 }')
[[ ${#devices[@]} -eq 1 && "${devices[0]}" =~ ^emulator-[0-9]+$ ]]
export ANDROID_SERIAL="${devices[0]}"
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
[[ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" == 35 ]]
[[ "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" == x86_64 ]]
[[ "$(adb shell wm size | tr -d '\r')" == 'Physical size: 1404x1872' ]]
[[ "$(adb shell wm density | tr -d '\r')" == 'Physical density: 280' ]]
adb shell settings put system font_scale 1.0
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
[[ "$(adb shell settings get system font_scale | tr -d '\r')" == 1.0 ]]
[[ "$(adb shell settings get system accelerometer_rotation | tr -d '\r')" == 0 ]]
[[ "$(adb shell settings get system user_rotation | tr -d '\r')" == 0 ]]
adb shell wm size
adb shell wm density
./gradlew :core:assembleDebugAndroidTest :study:assembleDebugAndroidTest --no-daemon --no-configuration-cache
# Disposable CI emulator only. Never provision a PIN on a personal device.
pin=638294
adb shell locksettings set-pin "$pin" >/dev/null
cleanup() {
    local rc=$?
    if (( rc != 0 )); then
        local dir=study/build/reports/ci-emulator
        mkdir -p "$dir" || true
        adb shell wm size > "$dir/size.txt" 2>&1 || true
        adb shell wm density > "$dir/density.txt" 2>&1 || true
        adb shell dumpsys activity activities > "$dir/activities.txt" 2>&1 || true
        adb exec-out screencap -p > "$dir/failure.png" 2>/dev/null || true
    fi
    adb shell locksettings clear --old "$pin" >/dev/null 2>&1 || true
    exit "$rc"
}
trap cleanup EXIT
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
since=$(python3 -c 'import time; print(time.time() - 1)')
./gradlew :core:createDebugAndroidTestCoverageReport \
  -Pandroid.enableAdditionalTestOutput=true \
  -Pandroid.testInstrumentationRunnerArguments.vaachakPdfCoverageCapture=true \
  --no-daemon --no-configuration-cache --stacktrace
python3 tools/ci/worker_coverage.py aggregate --since "$since"
./gradlew :study:createDebugAndroidTestCoverageReport --no-daemon --no-configuration-cache --stacktrace
