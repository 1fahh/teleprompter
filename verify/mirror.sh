#!/usr/bin/env bash
# Proves "Espelhar o vídeo gravado" only changes the recorded file: for mirror off and on, writes the setting,
# opens the record screen of the first script, screenshots the preview and records a 2 s take. Prints how far
# each preview and each take's first frame is from the mirror-off preview, as-is and flipped.
# Expected: both previews match as-is (preview is always mirrored); the mirror-off take matches the preview
# only when flipped and the mirror-on take matches it as-is. Needs a debuggable build with one script.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
OUT="$ROOT/verify/out"; mkdir -p "$OUT"
PKG=com.faah.recorder
ui() { python3 "$ROOT/verify/ui.py" "$@"; }

prefs() {
  cat <<EOF
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="c_mirrorVideo" value="$1" />
    <int name="p_countdownSec" value="0" />
</map>
EOF
}

SAVED=$(adb shell "run-as $PKG cat shared_prefs/settings.xml" 2>/dev/null || true)
for mirror in false true; do
  adb shell am force-stop $PKG
  prefs "$mirror" | adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat > shared_prefs/settings.xml'"
  adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 2
  ui tap "~" >/dev/null; sleep 2
  ui tap "Gravar" >/dev/null
  for _ in $(seq 1 15); do
    sleep 2
    adb exec-out screencap -p > "$OUT/mirror2-$mirror-preview.png"
    python3 -c "import sys; from PIL import Image; im=Image.open(sys.argv[1]).convert('L'); sys.exit(0 if max(im.getpixel((x,1300)) for x in range(0,im.width,20)) > 20 else 1)" "$OUT/mirror2-$mirror-preview.png" && break
  done
  sleep 2
  adb exec-out screencap -p > "$OUT/mirror2-$mirror-preview.png"
  ui tap "Gravar" >/dev/null; sleep 3; ui tap "Parar" >/dev/null; sleep 4
  ui find "Compartilhar" >/dev/null || { echo "FAIL: mirror=$mirror take did not reach review"; exit 1; }
  file=$(adb shell "ls -t /sdcard/Android/data/$PKG/files/Movies/takes/*/*.mp4" | tr -d '\r' | head -1)
  adb pull "$file" "$OUT/mirror2-$mirror-take.mp4" >/dev/null 2>&1
  ffmpeg -v error -y -ss 0.5 -i "$OUT/mirror2-$mirror-take.mp4" -frames:v 1 "$OUT/mirror2-$mirror-take.png"
done

adb shell am force-stop $PKG
[ -n "$SAVED" ] && printf '%s\n' "$SAVED" | adb shell "run-as $PKG sh -c 'cat > shared_prefs/settings.xml'"

python3 - "$OUT" <<'EOF'
import sys
from PIL import Image, ImageChops, ImageOps, ImageStat
out = sys.argv[1]
def crop_preview(p):
    # The 9:16 FIT_CENTER preview spans y 240..2160 on a 1080x2400 screen; the band below the text box is clean.
    return Image.open(p).convert("L").crop((0, 900, 1080, 1850))
def crop_take(p):
    im = Image.open(p).convert("L").resize((1080, 1920))
    return im.crop((0, 660, 1080, 1610))
def diff(a, b):
    return ImageStat.Stat(ImageChops.difference(a, b)).mean[0]
ref = crop_preview(f"{out}/mirror2-false-preview.png")
ok = True
for name, img, same in [("preview mirror=true", crop_preview(f"{out}/mirror2-true-preview.png"), "as-is"),
                        ("take mirror=false", crop_take(f"{out}/mirror2-false-take.png"), "flipped"),
                        ("take mirror=true", crop_take(f"{out}/mirror2-true-take.png"), "as-is")]:
    as_is, flipped = diff(ref, img), diff(ref, ImageOps.mirror(img))
    match = as_is < flipped if same == "as-is" else flipped < as_is
    ok &= match
    print(f"{name:20s} vs mirror-off preview: as-is {as_is:5.1f}  flipped {flipped:5.1f}  expected {same}: {'ok' if match else 'WRONG'}")
print("MIRROR PASS" if ok else "MIRROR FAIL")
sys.exit(0 if ok else 1)
EOF
