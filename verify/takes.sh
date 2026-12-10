#!/usr/bin/env bash
set -u
export PATH="$PATH:$HOME/Android/Sdk/platform-tools" ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; OUT="$ROOT/verify/out"; mkdir -p "$OUT"; UI="python3 $ROOT/verify/ui.py"
shot() { adb exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"; }
center() { $UI find "$1" | head -1 | python3 -c "import sys,re; n=list(map(int,re.findall(r'\d+',sys.stdin.readline())[:4])); print((n[0]+n[2])//2,(n[1]+n[3])//2)"; }
longpress() { read -r x y < <(center "$1"); adb shell input swipe $x $y $x $y 900; sleep 1; }
gallery() { adb shell content query --uri content://media/external/video/media --projection _display_name 2>/dev/null | grep -c "Faah_"; }
adb uninstall com.faah.recorder >/dev/null 2>&1; adb install -r $ROOT/app/build/outputs/apk/release/app-release.apk >/dev/null && echo installed
adb shell pm grant com.faah.recorder android.permission.CAMERA; adb shell pm grant com.faah.recorder android.permission.RECORD_AUDIO
adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'Roteiro com tres takes para testar selecao'" -n com.faah.recorder/.MainActivity >/dev/null 2>&1; sleep 4
for n in 1 2 3; do
  $UI tap "Gravar" >/dev/null; sleep 4; $UI tap "Gravar" >/dev/null; sleep 6; $UI tap "Parar" >/dev/null; sleep 4
  $UI find "Compartilhar" >/dev/null && echo "take $n saved"; adb shell input keyevent BACK; sleep 2
done
G0=$(gallery); echo "gallery before: $G0"
$UI tap "Gravações"; sleep 2; shot 01-takes
longpress "Take 1"; $UI find "1 selecionado" >/dev/null && echo "PASS long press selects a take"
$UI tap "Take 2"; sleep 1; $UI find "2 selecionados" >/dev/null && echo "PASS tap adds a take"; shot 02-two-selected
$UI find "Renomear" >/dev/null && echo "rename button present (should be disabled with 2)"
$UI tap "Baixar"; sleep 5; shot 03-saved; G1=$(gallery); echo "gallery after: $G1"; [ "$G1" -eq $((G0+2)) ] && echo "PASS saved 2 to gallery"
longpress "Take 3"; $UI tap "Renomear"; sleep 1; adb shell input text "Abertura"; sleep 1; $UI tap "Salvar"; sleep 2; shot 04-renamed
$UI find "Abertura" >/dev/null && echo "PASS rename take"
longpress "Abertura"; $UI tap "Take 1"; sleep 1; $UI tap "Compartilhar"; sleep 3; shot 05-share
adb shell dumpsys window | grep -m1 mCurrentFocus; adb shell input keyevent BACK; sleep 2
$UI find "selecionado" >/dev/null && { $UI tap "Cancelar seleção"; sleep 1; }
longpress "Take 2"; $UI tap "Apagar"; sleep 1; shot 06-delete-dialog; $UI find "Apagar este take?" >/dev/null && echo "PASS delete asks"
$UI tap "Apagar"; sleep 2; shot 07-after-delete
[ "$($UI dump | grep -c 'Take 2')" = 0 ] && $UI find "Take 1" >/dev/null && $UI find "Abertura" >/dev/null && echo "PASS deleted only Take 2"
echo "files: $(adb shell ls /sdcard/Android/data/com.faah.recorder/files/Movies/takes/*/ | grep -c mp4)"
$UI tap "Abertura"; sleep 3; shot 08-player
$UI dump | grep -iE "segundos|Posição|Reproduzir|Pausar|Tocar|config|Settings|Velocidade" | head
adb logcat -d | grep -E "FATAL EXCEPTION" -A5 | head -10; echo done
