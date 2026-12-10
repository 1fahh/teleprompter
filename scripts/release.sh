#!/usr/bin/env bash
# Builds the release APK and signs it with the release key, carrying the rotation proof from the
# old debug key so phones that installed a debug-signed build accept it as an update (data kept).
# Needs, outside the repo: $SIGNING_DIR/keystore.properties, the keystore it names, and
# $SIGNING_DIR/debug-to-release.lineage. Output: dist/faah-recorder-<versionName>.apk
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SIGNING_DIR="${SIGNING_DIR:-$HOME/.config/faah-recorder}"
PROPS="$SIGNING_DIR/keystore.properties"
LINEAGE="$SIGNING_DIR/debug-to-release.lineage"
[ -f "$PROPS" ] || { echo "missing $PROPS" >&2; exit 1; }
[ -f "$LINEAGE" ] || { echo "missing $LINEAGE" >&2; exit 1; }
prop() { grep "^$1=" "$PROPS" | cut -d= -f2-; }

DEBUG_KS=""
for candidate in "${ANDROID_USER_HOME:-}/debug.keystore" "$HOME/.config/.android/debug.keystore" "$HOME/.android/debug.keystore"; do
  [ -f "$candidate" ] && { DEBUG_KS="$candidate"; break; }
done
[ -n "$DEBUG_KS" ] || { echo "debug.keystore not found" >&2; exit 1; }

"$ROOT/scripts/gradle.sh" -q :app:assembleRelease
ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
APKSIGNER="$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)"
[ -n "${JAVA_HOME:-}" ] || JAVA_HOME="$(cd "$HOME" && mise where java@temurin-21 2>/dev/null || true)"
[ -n "${JAVA_HOME:-}" ] && export JAVA_HOME PATH="$JAVA_HOME/bin:$PATH"

VERSION="$(grep -m1 'versionName' "$ROOT/app/build.gradle.kts" | sed -E 's/.*"(.*)".*/\1/')"
OUT="$ROOT/dist/faah-recorder-$VERSION.apk"
mkdir -p "$ROOT/dist"
"$APKSIGNER" sign \
  --ks "$DEBUG_KS" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android \
  --next-signer --ks "$(prop storeFile)" --ks-key-alias "$(prop keyAlias)" \
  --ks-pass "pass:$(prop storePassword)" --key-pass "pass:$(prop keyPassword)" \
  --lineage "$LINEAGE" --rotation-min-sdk-version 28 \
  --out "$OUT" "$ROOT/app/build/outputs/apk/release/app-release.apk"
"$APKSIGNER" verify --print-certs "$OUT" | grep -E "Signer #1 certificate SHA-256" || true
echo "$OUT"
