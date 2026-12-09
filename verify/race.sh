#!/usr/bin/env bash
# Taps X (or Parar) right around the end of the countdown, when CameraX has created the Recording but
# has not reported Start yet, and proves the screen never sticks in a recording and leaves no orphan file.
# Needs the record screen open in portrait with the 3 s countdown.
# Usage: verify/race.sh [x|stop] [delay seconds ...]   (default: x 2.9 3.0 3.1 3.2 3.3 3.4)
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
PKG=com.faah.recorder
MODE="${1:-x}"; shift || true
DELAYS=("$@"); [ ${#DELAYS[@]} -eq 0 ] && DELAYS=(2.9 3.0 3.1 3.2 3.3 3.4)
ui() { python3 "$ROOT/verify/ui.py" "$@"; }
center() { ui find "$1" | python3 -c "import re,sys; a=list(map(int,re.findall(r'\d+',sys.stdin.readline())[:4])); print((a[0]+a[2])//2, (a[1]+a[3])//2)"; }
files() { adb shell "ls /sdcard/Android/data/$PKG/files/Movies/takes/*/*.mp4 2>/dev/null" | tr -d '\r' | xargs -n1 basename 2>/dev/null | sort; }
listed() { adb shell "run-as $PKG cat files/scripts.json" | python3 -c "import json,sys; [print(t['fileName']) for s in json.load(sys.stdin)['scripts'] for t in s['takes']]" | sort; }
orphans() { comm -23 <(files) <(listed); }

ui find "Descartar e voltar o texto ao começo" >/dev/null || { echo "FAIL: open the record screen first"; exit 1; }
read -r RX RY < <(center "Gravar")
read -r XX XY < <(center "Descartar e voltar o texto ao começo")
[ "$MODE" = stop ] && { TX=$RX; TY=$RY; } || { TX=$XX; TY=$XY; }
fails=0
for d in "${DELAYS[@]}"; do
  before=$(files | wc -l)
  adb shell "input tap $RX $RY; sleep $d; input tap $TX $TY"
  sleep 5
  if ui find "Parar" >/dev/null 2>&1; then
    # The record button is disabled during the countdown, so an early stop tap is ignored and the take runs on.
    [ "$MODE" = x ] && { echo "FAIL delay=$d: X tap left a running recording"; fails=$((fails + 1)); }
    adb shell input tap "$RX" "$RY"; sleep 4
    if ui find "Parar" >/dev/null 2>&1; then
      echo "FAIL delay=$d: stuck recording, Parar ignored"; fails=$((fails + 1)); continue
    fi
    echo "delay=$d: tap landed in the countdown and was ignored; a later Parar stopped the take"
  fi
  after=$(files | wc -l)
  if ui find "Compartilhar" >/dev/null 2>&1; then
    echo "delay=$d: stopped into review, files $before -> $after"
    adb shell input keyevent BACK; sleep 1.5; ui tap "Gravar" >/dev/null; sleep 6
  else
    echo "delay=$d: back to idle, files $before -> $after"
    [ "$MODE" = x ] && [ "$after" -ne "$before" ] && { echo "FAIL delay=$d: X left a file"; fails=$((fails + 1)); }
  fi
  sleep 1
done
o=$(orphans)
[ -n "$o" ] && { echo "FAIL orphan take files not in scripts.json:"; echo "$o"; fails=$((fails + 1)); }
adb logcat -d | grep -E "FATAL EXCEPTION|ERROR_RECORDING_GARBAGE_COLLECTED" && fails=$((fails + 1))
[ $fails -eq 0 ] && echo "RACE PASS ($MODE)" || { echo "RACE FAIL ($MODE): $fails"; exit 1; }
