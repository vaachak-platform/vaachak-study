#!/usr/bin/env bash
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true ]]
python3 tools/ci/test_worker_coverage.py
# Named, bounded checks; no writes until the exact disposable emulator is proven.
python3 tools/ci/test_sonar_preflight.py
ANDROID_SERIAL=$(python3 tools/ci/sonar_preflight.py)
export ANDROID_SERIAL
adb -s "$ANDROID_SERIAL" shell wm size
adb -s "$ANDROID_SERIAL" shell wm density
./gradlew :core:assembleDebugAndroidTest :study:assembleDebugAndroidTest --no-daemon --no-configuration-cache
# Disposable CI emulator only. Never provision a PIN on a personal device.
pin=638294
adb -s "$ANDROID_SERIAL" shell locksettings set-pin "$pin" >/dev/null
cleanup() {
    local rc=$?
    if (( rc != 0 )); then
        local dir=study/build/reports/ci-emulator
        mkdir -p "$dir" || true
        adb -s "$ANDROID_SERIAL" shell wm size > "$dir/size.txt" 2>&1 || true
        adb -s "$ANDROID_SERIAL" shell wm density > "$dir/density.txt" 2>&1 || true
        adb -s "$ANDROID_SERIAL" shell dumpsys activity activities > "$dir/activities.txt" 2>&1 || true
        adb -s "$ANDROID_SERIAL" exec-out screencap -p > "$dir/failure.png" 2>/dev/null || true
    fi
    adb -s "$ANDROID_SERIAL" shell locksettings clear --old "$pin" >/dev/null 2>&1 || true
    exit "$rc"
}
trap cleanup EXIT
adb -s "$ANDROID_SERIAL" shell svc power stayon true
adb -s "$ANDROID_SERIAL" shell input keyevent KEYCODE_SLEEP
sleep 1
adb -s "$ANDROID_SERIAL" shell input keyevent KEYCODE_WAKEUP
sleep 1
adb -s "$ANDROID_SERIAL" shell input keyevent KEYCODE_MENU
size=$(adb -s "$ANDROID_SERIAL" shell wm size | tr -d '\r' | sed -nE 's/^Physical size: ([0-9]+)x([0-9]+)$/\1 \2/p')
read -r width height <<< "$size"
adb -s "$ANDROID_SERIAL" shell input swipe "$((width / 2))" "$((height * 85 / 100))" "$((width / 2))" "$((height / 4))" 350
adb -s "$ANDROID_SERIAL" shell input text "$pin"
adb -s "$ANDROID_SERIAL" shell input keyevent KEYCODE_ENTER
sleep 2
adb -s "$ANDROID_SERIAL" shell locksettings verify --old "$pin" >/dev/null
since=$(python3 -c 'import time; print(time.time() - 1)')
./gradlew :core:createDebugAndroidTestCoverageReport \
  -Pandroid.enableAdditionalTestOutput=true \
  -Pandroid.testInstrumentationRunnerArguments.vaachakPdfCoverageCapture=true \
  --no-daemon --no-configuration-cache --stacktrace
python3 tools/ci/worker_coverage.py aggregate --since "$since"
./gradlew :study:createDebugAndroidTestCoverageReport --no-daemon --no-configuration-cache --stacktrace
