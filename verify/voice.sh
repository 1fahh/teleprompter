#!/usr/bin/env bash
# Voice mode end to end: switch to Voz, check the camera is released, record with a pause, stop,
# check the .m4a is audio only, save it to the phone and switch back to Vídeo.
set -u
export PATH="$PATH:$HOME/Android/Sdk/platform-tools" ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; OUT="$ROOT/verify/out"; mkdir -p "$OUT"; UI="python3 $ROOT/verify/ui.py"
APK="${1:-$ROOT/app/build/outputs/apk/release/app-release.apk}"
shot() { adb exec-out screencap -p > "$OUT/voice-$1.png"; }
camera_clients() { adb shell dumpsys media.camera | grep -c "Client Package Name: com.faah.recorder"; }
adb uninstall com.faah.recorder >/dev/null 2>&1; adb install -r "$APK" >/dev/null
adb shell pm grant com.faah.recorder android.permission.CAMERA; adb shell pm grant com.faah.recorder android.permission.RECORD_AUDIO
adb shell am start -W -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'Teste de gravação só com a voz enquanto o texto rola'" -n com.faah.recorder/.MainActivity >/dev/null 2>&1; sleep 3
$UI tap "Gravar" >/dev/null; sleep 5; echo "camera clients in video mode: $(camera_clients)"
$UI tap "Modo voz" >/dev/null; sleep 3; shot 1-idle; echo "camera clients in voice mode: $(camera_clients)"
$UI find "Só a voz é gravada" >/dev/null && echo "PASS voice caption shown"
$UI tap "Gravar" >/dev/null; for _ in $(seq 1 15); do $UI find "Parar" >/dev/null 2>&1 && break; sleep 1; done; sleep 2; shot 2-recording
$UI find "Modo voz" >/dev/null 2>&1 && echo "FAIL mode switch visible while recording" || echo "PASS mode switch hidden while recording"
$UI tap "Pausar a gravação" >/dev/null; sleep 2; $UI tap "Continuar a gravação" >/dev/null; sleep 3
$UI tap "Parar" >/dev/null; sleep 4; shot 3-review
$UI find "Salvar no celular" >/dev/null && echo "PASS review shows Salvar no celular"
F=$(adb shell "ls /sdcard/Android/data/com.faah.recorder/files/Movies/takes/*/*.m4a" 2>/dev/null | tr -d '\r' | head -1)
[ -n "$F" ] && { adb pull "$F" "$OUT/voice.m4a" >/dev/null 2>&1; echo "file: $(basename "$F")"; ffprobe -v error -show_entries stream=codec_type,codec_name,sample_rate,channels:format=duration -of compact "$OUT/voice.m4a"; } || echo "FAIL no .m4a written"
$UI tap "Salvar no celular" >/dev/null; sleep 3; shot 4-saved
adb shell content query --uri content://media/external/audio/media --projection _display_name:relative_path 2>/dev/null | grep -i faah
adb shell input keyevent BACK; sleep 2; $UI tap "Gravações" >/dev/null; sleep 2; shot 5-takes
$UI tap "Gravar" >/dev/null; sleep 4; $UI tap "Modo vídeo" >/dev/null; sleep 5; echo "camera clients back in video mode: $(camera_clients)"; shot 6-video-again
adb logcat -d | grep -c "FATAL EXCEPTION" | sed 's/^/fatal: /'
