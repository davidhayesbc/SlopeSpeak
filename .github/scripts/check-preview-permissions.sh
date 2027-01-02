#!/usr/bin/env bash
# The single intentional new capability for the optional WB feed is INTERNET.
# Retain the existing privacy gate; run on the unsigned candidate and signed APK.
set -euo pipefail
permissions="${1:?Provide aapt2 dump permissions output}"
grep -Fxq "uses-permission: name='android.permission.INTERNET'" "$permissions" || {
  echo 'Direct-feed build is missing expected INTERNET permission' >&2; exit 1
}
if grep -E 'android[.]permission[.](RECORD_AUDIO|ACCESS_FINE_LOCATION|ACCESS_COARSE_LOCATION|ACCESS_BACKGROUND_LOCATION|READ_SMS|SEND_SMS|RECEIVE_SMS|READ_CONTACTS|READ_CALL_LOG|BLUETOOTH_CONNECT|BLUETOOTH_SCAN|BIND_NOTIFICATION_LISTENER_SERVICE)' "$permissions"; then
  echo 'Unexpected capability in reader preview' >&2; exit 1
fi
