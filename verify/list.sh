#!/usr/bin/env bash
set -u
export PATH="$PATH:$HOME/Android/Sdk/platform-tools" ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; OUT="$ROOT/verify/out"; mkdir -p "$OUT"; UI="python3 $ROOT/verify/ui.py"
shot() { adb exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"; }
center() { $UI find "$1" | head -1 | python3 -c "import sys,re; n=list(map(int,re.findall(r'\d+',sys.stdin.readline())[:4])); print((n[0]+n[2])//2,(n[1]+n[3])//2)"; }
longpress() { read -r x y < <(center "$1"); adb shell input swipe $x $y $x $y 900; sleep 1; }
count() { $UI dump | grep -c "$1"; }
adb uninstall com.faah.recorder >/dev/null 2>&1; adb install -r $ROOT/app/build/outputs/apk/release/app-release.apk >/dev/null && echo installed
adb shell pm grant com.faah.recorder android.permission.CAMERA; adb shell pm grant com.faah.recorder android.permission.RECORD_AUDIO
for t in "Câmera teste alfa com texto" "Roteiro beta para gravar" "Gama sobre IA e governança"; do
  adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'$t'" -n com.faah.recorder/.MainActivity >/dev/null 2>&1; sleep 4
  $UI find "Gravar" >/dev/null && echo "editor open for: $t"; adb shell input keyevent BACK; sleep 2
done
sleep 1; shot 01-list
$UI find "3 roteiros" && echo "PASS three scripts"
$UI find "Ajustes" >/dev/null && echo "PASS gear present"
$UI tap "Buscar roteiro"; sleep 1; adb shell input text "camera"; sleep 1; adb shell input keyevent BACK; sleep 1; shot 02-search
[ "$(count 'Roteiro beta')" = 0 ] && $UI find "Câmera teste alfa" >/dev/null && echo "PASS search without accent"
$UI tap "Limpar busca"; sleep 1
longpress "Roteiro beta"; shot 03-selected
$UI find "1 selecionado" >/dev/null && echo "PASS long press selects"
$UI tap "Gama sobre IA"; sleep 1; $UI find "2 selecionados" >/dev/null && echo "PASS tap adds to selection"
$UI tap "Copiar"; sleep 1; shot 04-copied
$UI find "5 roteiros" >/dev/null && $UI find "(cópia)" >/dev/null && echo "PASS copy made 2 copies"
longpress "Câmera teste alfa"; $UI tap "Renomear"; sleep 1; shot 05-rename-dialog
adb shell input text "Titulo%snovo"; sleep 1; $UI tap "Salvar"; sleep 1; shot 06-renamed
$UI find "Titulo novo" >/dev/null && echo "PASS rename"
longpress "Roteiro beta para gravar (cópia)"; $UI tap "Gama sobre IA e governança (cópia)"; sleep 1
$UI tap "Apagar"; sleep 1; shot 07-delete-dialog
$UI find "Apagar 2 roteiros?" >/dev/null && echo "PASS delete asks"
$UI tap "Apagar" ; sleep 1; shot 08-after-delete
$UI find "3 roteiros" >/dev/null && [ "$(count '(cópia)')" = 0 ] && echo "PASS delete removed only the 2 copies"
$UI find "Roteiro beta para gravar" >/dev/null && $UI find "Gama sobre IA" >/dev/null && echo "PASS originals kept"
$UI tap "Ajustes"; sleep 3; shot 09-settings; $UI find "Teleprompter" >/dev/null && echo "PASS settings opens"
$UI tap "Câmera"; sleep 2; shot 10-settings-camera; $UI find "Filtro" >/dev/null && echo "PASS camera tab"
adb shell input keyevent BACK; sleep 1; $UI find "Roteiros" >/dev/null && echo "PASS back to list"
adb logcat -d | grep -E "FATAL|AndroidRuntime: " | head -5; echo done
