#!/usr/bin/env bash
# Boots the faah_test emulator headless (emulated front camera) and waits until Android is ready.
set -euo pipefail
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
if adb devices | grep -q '^emulator-'; then echo "emulator already running"; exit 0; fi
nohup emulator -avd faah_test -no-window -no-audio -no-snapshot -no-boot-anim \
  -gpu swiftshader_indirect -camera-front emulated -camera-back none -memory 3072 \
  > /tmp/faah-emulator.log 2>&1 &
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; do sleep 2; done
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
echo "emulator ready"
