#!/usr/bin/env bash
set -euo pipefail
test -c /dev/kvm
getfacl -p /dev/kvm > "$RUNNER_TEMP/slope-kvm.acl"
sudo -n setfacl --modify "u:$(id -un):rw" /dev/kvm
mkdir -p "$ANDROID_USER_HOME" "$ANDROID_AVD_HOME"
echo no | "$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager" create avd --force --name slopespeak-ci --package 'system-images;android-35;default;x86_64' --device pixel_2 --path "$ANDROID_AVD_HOME/slopespeak-ci.avd"
test -f "$ANDROID_AVD_HOME/slopespeak-ci.ini"
"$ANDROID_HOME/emulator/emulator" -list-avds | grep -Fx slopespeak-ci
"$ANDROID_HOME/emulator/emulator" -accel-check
adb start-server
nohup "$ANDROID_HOME/emulator/emulator" -avd slopespeak-ci -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -accel on -no-snapshot -no-metrics > "$RUNNER_TEMP/slope-emulator.log" 2>&1 < /dev/null &
pid=$!
deadline=$((SECONDS + 600))
until [[ "$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" = 1 ]]; do
  if ! kill -0 "$pid" 2>/dev/null || (( SECONDS >= deadline )); then
    tail -n 100 "$RUNNER_TEMP/slope-emulator.log" || true
    exit 1
  fi
  sleep 5
done
adb shell input keyevent 82
adb shell svc wifi disable
adb shell svc data disable
