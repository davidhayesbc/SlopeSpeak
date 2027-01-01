#!/usr/bin/env bash
set -euo pipefail
umask 077
: "${KEYSTORE_B64:?Configure SLOPESPEAK_KEYSTORE_B64}"
: "${KEYSTORE_PASSWORD:?Configure SLOPESPEAK_KEYSTORE_PASSWORD}"
: "${EXPECTED_CERT_SHA256:?Configure SLOPESPEAK_CERT_SHA256}"
key="$RUNNER_TEMP/slopespeak-preview.p12"
aligned="$RUNNER_TEMP/slopespeak-aligned.apk"
trap 'rm -f "$key" "$aligned"' EXIT
mkdir -p dist
printf '%s' "$KEYSTORE_B64" | base64 --decode > "$key"
unset KEYSTORE_B64
tools="$ANDROID_HOME/build-tools/36.0.0"
"$tools/zipalign" -f -P 16 4 app/build/outputs/apk/release/app-release-unsigned.apk "$aligned"
"$tools/apksigner" sign --ks "$key" --ks-type PKCS12 \
  --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEYSTORE_PASSWORD --out "dist/$APK_NAME" "$aligned"
"$tools/apksigner" verify --verbose --print-certs "dist/$APK_NAME" > "$RUNNER_TEMP/slope-cert.txt"
cert="$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' "$RUNNER_TEMP/slope-cert.txt" | head -n 1 | tr '[:upper:]' '[:lower:]')"
expected="$(printf '%s' "$EXPECTED_CERT_SHA256" | tr -d '[:space:]:' | tr '[:upper:]' '[:lower:]')"
[[ "$expected" =~ ^[0-9a-f]{64}$ && "$cert" = "$expected" ]]
"$tools/aapt2" dump badging "dist/$APK_NAME" > "$RUNNER_TEMP/slope-badging.txt"
grep -F "package: name='com.davidhayesbc.slopespeak' versionCode='$GITHUB_RUN_NUMBER' versionName='$SLOPESPEAK_VERSION_NAME'" "$RUNNER_TEMP/slope-badging.txt"
if grep -q '^application-debuggable' "$RUNNER_TEMP/slope-badging.txt"; then exit 1; fi
"$tools/aapt2" dump permissions "dist/$APK_NAME" > "$RUNNER_TEMP/slope-permissions.txt"
if grep -E 'android.permission.(INTERNET|RECORD_AUDIO|ACCESS_FINE_LOCATION|ACCESS_BACKGROUND_LOCATION|READ_SMS|BLUETOOTH_CONNECT|BIND_NOTIFICATION_LISTENER_SERVICE)' "$RUNNER_TEMP/slope-permissions.txt"; then
  echo 'Unexpected capability in reader preview' >&2; exit 1
fi
rm -f dist/*.idsig
(cd dist && sha256sum "$APK_NAME" > SHA256SUMS.txt)
printf '%s\n' "$RELEASE_TAG" > dist/TAG.txt
printf 'Version: %s\nBuild: %s\nCommit: %s\nCertificate SHA-256: %s\n' "$SLOPESPEAK_VERSION_NAME" "$GITHUB_RUN_NUMBER" "$GITHUB_SHA" "$cert" > dist/BUILD_INFO.txt
cat > dist/RELEASE_NOTES.md <<EOF
SlopeSpeak $RELEASE_TAG - M2 mountain notification preview.

Start ride verifies the selected headset with a harmless ready phrase, then enables fresh announcements. No separate test session or confirmation. Rules > Apps/Chats/Tags supports messaging defaults and Work/Leisure restrictions. Rules > Mountain alerts enables opt-in My Epic/Peak Live sources, selected Whistler alpine lifts/statuses and operations categories. Only recognized notification shapes are read; Android per-lift push availability and actual formats still need phone validation. Home > Voice chooses an offline English voice; speech gain defaults to 120% (10-150%), with peak limiting and Android-managed music ducking. Diagnostics copies non-sensitive counters. No direct feeds, Internet permission or persistent message/audio files. See [M2 mountain test guide](https://github.com/$GITHUB_REPOSITORY/blob/$RELEASE_TAG/docs/M2_MOUNTAIN_TEST.md) and [M1 reader test guide](https://github.com/$GITHUB_REPOSITORY/blob/$RELEASE_TAG/docs/M1_READER_TEST.md). Real notifications require Android 36+.

Built and tested in Android CI; release certificate and APK SHA-256 verified. The install-and-launch check runs on an emulator. Physical Pixel/Chips testing of this build remains pending. Future previews signed with the same certificate can update in place.
EOF
