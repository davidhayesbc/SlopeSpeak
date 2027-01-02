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
bash .github/scripts/check-preview-permissions.sh "$RUNNER_TEMP/slope-permissions.txt"
rm -f dist/*.idsig
(cd dist && sha256sum "$APK_NAME" > SHA256SUMS.txt)
printf '%s\n' "$RELEASE_TAG" > dist/TAG.txt
printf 'Version: %s\nBuild: %s\nCommit: %s\nCertificate SHA-256: %s\n' "$SLOPESPEAK_VERSION_NAME" "$GITHUB_RUN_NUMBER" "$GITHUB_SHA" "$cert" > dist/BUILD_INFO.txt
cat > dist/RELEASE_NOTES.md <<EOF
SlopeSpeak $RELEASE_TAG - M2 optional direct WB lift-feed preview.

Start ride verifies the selected headset with a harmless ready phrase, then enables fresh announcements. No separate test session or confirmation. Rules > Apps/Chats/Tags supports messaging defaults, optional group-name announcements, local group/chat search and stable-ID Work/Leisure restrictions; Brief is still app-only. Rules > Mountain alerts enables the opt-in WB direct source and selected alpine lifts/statuses. My Epic and Peak Live sources were retired because Android per-lift push alerts are unavailable in field testing. Normal messaging still requires explicit fresh MessagingStyle and all conversation and privacy rules. Home > Voice chooses an offline English voice; speech gain defaults to 120% (10-300%), with peak limiting and Android-managed music ducking. Diagnostics copies non-sensitive counters. The new WB live lift feed is Off by default and only polls during an explicitly started, verified ride in an enabled mode. Choose 30 seconds or 1/2/5/10/15/30/60 minutes (1 minute default). First snapshot is silent; stale or missing data is not guessed. Use only with provider permission. Internet permission is required for this optional source; normal message reading and speech remain local, with no persistent message/audio files. See [M2 mountain test guide](https://github.com/$GITHUB_REPOSITORY/blob/$RELEASE_TAG/docs/M2_MOUNTAIN_TEST.md) and [M1 reader test guide](https://github.com/$GITHUB_REPOSITORY/blob/$RELEASE_TAG/docs/M1_READER_TEST.md). Real notifications require Android 36+.

Built and tested in Android CI; release certificate and APK SHA-256 verified. The install-and-launch check runs on an emulator. Physical Pixel/Chips testing of this build remains pending. Future previews signed with the same certificate can update in place.
EOF
