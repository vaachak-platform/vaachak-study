#!/usr/bin/env bash
set -euo pipefail
umask 077
[[ -z "${CI:-}" && -z "${GITHUB_ACTIONS:-}" ]] || { echo 'Local signing only'; exit 1; }
cd "$(git rev-parse --show-toplevel)"
mode="${1:-release}"
[[ "$mode" == release || "$mode" == registration ]] || exit 1
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
bt="$sdk/build-tools/36.0.0"
key="${STUDY_KEYSTORE:-$HOME/.vaachak/signing/vaachak-study-release.p12}"
alias="${STUDY_KEY_ALIAS:-vaachak-study-release}"
[[ -f "$key" && -x "$bt/apksigner" && -x "$bt/zipalign" && -x "$bt/aapt" ]]
# Verify the expected certificate separately against the registered fingerprint.
: "${STUDY_CERT_SHA256:?Set STUDY_CERT_SHA256 to the independently recorded certificate fingerprint}"
out="${STUDY_RELEASE_DIR:-$HOME/Downloads/vaachak-study-artifacts}"
mkdir -p "$out"
unset STUDY_REGISTRATION_ASSETS
if [[ "$mode" == registration ]]; then
  : "${STUDY_CHALLENGE_FILE:?Set path to the exact console-provided adi-registration.properties file}"
  [[ -s "$STUDY_CHALLENGE_FILE" ]]
  assets=$(mktemp -d)
  trap 'rm -rf "$assets"' EXIT
  cp "$STUDY_CHALLENGE_FILE" "$assets/adi-registration.properties"
  export STUDY_REGISTRATION_ASSETS="$assets"
fi
./gradlew :study:clean :study:assembleRelease --no-daemon --no-configuration-cache --stacktrace
unsigned=study/build/outputs/apk/release/study-release-unsigned.apk
[[ -f "$unsigned" ]]
version=$(sed -nE 's/^appVersion = "([^"]+)"/\1/p' gradle/libs.versions.toml)
final="$out/VaachakStudy-v${version}-${mode}.apk"
[[ ! -e "$final" ]] || { echo 'Output exists; move it before rebuilding'; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"; if [[ -n "${assets:-}" ]]; then rm -rf "$assets"; fi' EXIT
"$bt/zipalign" -P 16 -f 4 "$unsigned" "$tmp/aligned.apk"
# apksigner prompts interactively for passwords; never pass secrets in CLI arguments.
"$bt/apksigner" sign --ks "$key" --ks-key-alias "$alias" --out "$tmp/signed.apk" "$tmp/aligned.apk"
"$bt/zipalign" -c -P 16 4 "$tmp/signed.apk"
"$bt/apksigner" verify --verbose --print-certs "$tmp/signed.apk" > "$tmp/cert.txt"
actual=$(sed -nE 's/^Signer #1 certificate SHA-256 digest: (.*)/\1/p' "$tmp/cert.txt" | tr '[:upper:]' '[:lower:]')
expected=$(printf '%s' "$STUDY_CERT_SHA256" | tr -d ':[:space:]' | tr '[:upper:]' '[:lower:]')
[[ "$actual" == "$expected" && ${#expected} == 64 ]]
"$bt/aapt" dump badging "$tmp/signed.apk" > "$tmp/badging.txt"
grep -q "package: name='org.vaachak.reader.study'" "$tmp/badging.txt"
grep -q "versionName='$version'" "$tmp/badging.txt"
! grep -q 'application-debuggable' "$tmp/badging.txt"
python3 - "$tmp/signed.apk" "$mode" <<'PY2'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as apk:
    exists = 'assets/adi-registration.properties' in apk.namelist()
    if exists != (sys.argv[2] == 'registration'):
        raise SystemExit('Unexpected registration asset state')
PY2
mv "$tmp/signed.apk" "$final"
shasum -a 256 "$final" > "$final.sha256"
cat "$final.sha256"
echo "Verified signature, certificate, package and registration asset: $final"
echo 'Registration APK is not a release artifact. Test exact release APK on both device classes before publication.'
