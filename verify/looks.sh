#!/usr/bin/env bash
# Proves the GPU looks change the live preview: for each look id, writes it into the app's settings,
# opens the record screen of the first script, screenshots it and prints color stats of the preview.
# Needs a debuggable build with at least one script. Usage: verify/looks.sh [NATURAL CINEMA MONO ...]
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
OUT="$ROOT/verify/out"; mkdir -p "$OUT"
PKG=com.faah.recorder
ui() { python3 "$ROOT/verify/ui.py" "$@"; }

LOOKS=("$@"); [ $# -eq 0 ] && LOOKS=(NATURAL CINEMA MONO NATURAL)

prefs() {
  cat <<EOF
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="c_look">$1</string>
    <float name="c_lookIntensity" value="1.0" />
</map>
EOF
}

i=0
for look in "${LOOKS[@]}"; do
  i=$((i + 1))
  adb shell am force-stop $PKG
  prefs "$look" | adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat > shared_prefs/settings.xml'"
  adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 2
  ui tap "~" >/dev/null
  sleep 2
  ui tap "Gravar" >/dev/null
  shot="$OUT/look-$i-$look.png"
  # A cold CameraX start on the emulator retries init for ~6 s while it looks for the missing back camera.
  for _ in $(seq 1 15); do
    sleep 2
    adb exec-out screencap -p > "$shot"
    python3 -c "import sys; from PIL import Image; im=Image.open(sys.argv[1]).convert('L'); sys.exit(0 if max(im.getpixel((x,1300)) for x in range(0,im.width,20)) > 20 else 1)" "$shot" && break
  done
  sleep 2
  adb exec-out screencap -p > "$shot"
  python3 - "$shot" "$look" <<'EOF'
import colorsys, sys
from PIL import Image
im = Image.open(sys.argv[1]).convert("RGB")
w, h = im.size
region = [(x, y) for y in range(int(h * 0.40), int(h * 0.75), 6) for x in range(0, w, 6)]
px = [im.getpixel(p) for p in region]
sat = sum(colorsys.rgb_to_hsv(*(c / 255 for c in p))[1] for p in px) / len(px)
lum = sum(0.2126 * p[0] + 0.7152 * p[1] + 0.0722 * p[2] for p in px) / len(px)
rb = sum(p[0] - p[2] for p in px) / len(px)
corner = [im.getpixel((x, y)) for y in range(int(h * 0.70), int(h * 0.75), 4) for x in range(0, int(w * 0.08), 4)]
corner_lum = sum(0.2126 * p[0] + 0.7152 * p[1] + 0.0722 * p[2] for p in corner) / len(corner)
print(f"{sys.argv[2]:8s} saturation={sat:.3f} luma={lum:6.1f} red-blue={rb:6.1f} left-edge-luma={corner_lum:6.1f}  {sys.argv[1]}")
EOF
done
adb logcat -d | grep -E "FaahLook|AndroidRuntime: FATAL" || echo "no FaahLook errors, no crashes"
