#!/usr/bin/env bash
# Stops a take right after CameraX reports Start, before the muxer has a keyframe, and proves the user sees
# "Gravação curta demais. Tente de novo." (no raw error code) and that no file is left behind.
# Needs the record screen open in portrait with the 3 s countdown.
# Usage: verify/shorttake.sh [delay seconds ...]   (default: 3.05 3.1 3.1 3.15 3.1 3.05)
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
OUT="$ROOT/verify/out"; mkdir -p "$OUT"
PKG=com.faah.recorder
DELAYS=("$@"); [ ${#DELAYS[@]} -eq 0 ] && DELAYS=(3.05 3.1 3.1 3.15 3.1 3.05)
ui() { python3 "$ROOT/verify/ui.py" "$@"; }
center() { ui find "$1" | python3 -c "import re,sys; a=list(map(int,re.findall(r'\d+',sys.stdin.readline())[:4])); print((a[0]+a[2])//2, (a[1]+a[3])//2)"; }
files() { adb shell "ls /sdcard/Android/data/$PKG/files/Movies/takes/*/*.mp4 2>/dev/null" | tr -d '\r' | wc -l; }

ui find "Descartar e voltar o texto ao começo" >/dev/null || { echo "FAIL: open the record screen first"; exit 1; }
read -r RX RY < <(center "Gravar")
for d in "${DELAYS[@]}"; do
  before=$(files)
  adb logcat -c
  adb shell "input tap $RX $RY; sleep $d; input tap $RX $RY"
  sleep 0.4
  adb exec-out screencap -p > "$OUT/shorttake-$d.png"
  toast=$(ui dump | grep -E "curta demais|erro|Não foi possível" || true)
  sleep 4
  if ui find "Compartilhar" >/dev/null 2>&1; then
    echo "delay=$d: take was long enough and opened the review"
    adb shell input keyevent BACK; sleep 1.5; ui tap "Gravar" >/dev/null; sleep 6
    continue
  fi
  after=$(files)
  if adb logcat -d | grep -q "Take finalized with error 8"; then
    echo "delay=$d: ERROR_NO_VALID_DATA hit, files $before -> $after, on screen: ${toast:-<none>}"
    [ "$after" -eq "$before" ] || { echo "FAIL: short take left a file"; exit 1; }
    echo "$toast" | grep -q "Gravação curta demais. Tente de novo." || { echo "FAIL: expected the short-take message"; exit 1; }
    echo "$toast" | grep -q "erro" && { echo "FAIL: raw error code shown"; exit 1; }
    echo "SHORTTAKE PASS (screenshot $OUT/shorttake-$d.png)"
    exit 0
  fi
  echo "delay=$d: no short take (files $before -> $after)"
done
echo "SHORTTAKE INCONCLUSIVE: no delay hit the no-keyframe window"
exit 2
