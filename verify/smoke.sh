#!/usr/bin/env bash
# End-to-end check on a running emulator: install, create a script by sharing text, record a take,
# stop, and prove the take exists as a playable video. Screenshots land in verify/out/.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
OUT="$ROOT/verify/out"; mkdir -p "$OUT"
PKG=com.faah.recorder
APK="${1:-$ROOT/app/build/outputs/apk/debug/app-debug.apk}"
ui() { python3 "$ROOT/verify/ui.py" "$@"; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; echo "screenshot $OUT/$1.png"; }
fail() { echo "FAIL: $*"; adb logcat -d -s AndroidRuntime:E | tail -40; exit 1; }

adb uninstall $PKG >/dev/null 2>&1 || true
adb install -r "$APK" >/dev/null
adb shell pm grant $PKG android.permission.CAMERA
adb shell pm grant $PKG android.permission.RECORD_AUDIO
# Android shows a one-time "Viewing full screen" prompt over immersive apps that swallows the first tap.
adb shell settings put secure immersive_mode_confirmations confirmed
adb logcat -c

adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 2; shot 01-list-empty
# adb shell joins its arguments into one remote command line, so the text needs its own quotes.
TEXT="Fala, pessoal! Este é um roteiro de teste do Faah Recorder com várias palavras para rolar na tela enquanto eu gravo um take curto."
adb shell am start -W -a android.intent.action.SEND -t text/plain \
  --es android.intent.extra.TEXT "'$TEXT'" \
  -n $PKG/.MainActivity >/dev/null || fail "share intent did not start the app"
sleep 2; shot 02-editor
ui find "palavras" >/dev/null || fail "editor did not show the word count"

ui tap "Gravar"; sleep 4; shot 03-record-idle
ui tap "Gravar"
# The first camera open after a cold boot can take several seconds, so wait for the control instead of a fixed time.
for _ in $(seq 1 20); do ui find "Parar" >/dev/null 2>&1 && break; sleep 1; done
sleep 2; shot 04-recording
ui find "Parar" >/dev/null || fail "no stop control while recording"
ui tap "Pausar a gravação" && sleep 2 && shot 05-paused && ui tap "Continuar a gravação" || true
sleep 3
ui tap "Parar"; sleep 4; shot 06-review
ui find "Compartilhar" >/dev/null || fail "review screen did not open after stop"

FILE=$(adb shell "ls /sdcard/Android/data/$PKG/files/Movies/takes/*/*.mp4" 2>/dev/null | tr -d '\r' | head -1)
[ -n "$FILE" ] || fail "no take file was written"
adb pull "$FILE" "$OUT/take.mp4" >/dev/null
DUR=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$OUT/take.mp4")
STREAMS=$(ffprobe -v error -show_entries stream=codec_type,width,height -of csv=p=0 "$OUT/take.mp4" | tr '\n' ' ')
echo "take: $FILE duration=${DUR}s streams: $STREAMS"
awk "BEGIN{exit !($DUR > 2)}" || fail "take shorter than 2s"
if adb logcat -d -s AndroidRuntime:E | grep -q "FATAL EXCEPTION"; then fail "app crashed"; fi
echo "SMOKE PASS"
