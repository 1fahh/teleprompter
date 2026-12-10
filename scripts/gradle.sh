#!/usr/bin/env bash
# Runs the Gradle wrapper with a JDK 17+ and the Android SDK. Builds are serialized with flock
# (when available) so parallel agents in separate worktrees never run two Gradle builds at once.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
if [ -z "${JAVA_HOME:-}" ] || [ ! -x "${JAVA_HOME}/bin/java" ]; then
  if command -v mise >/dev/null 2>&1 && MISE_JAVA="$(cd "$HOME" && mise where java@temurin-21 2>/dev/null)"; then
    export JAVA_HOME="$MISE_JAVA"
  else
    unset JAVA_HOME
  fi
fi
[ -n "${JAVA_HOME:-}" ] && export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
cd "$ROOT"
if command -v flock >/dev/null 2>&1; then
  exec flock "${TMPDIR:-/tmp}/faah-recorder-gradle.lock" ./gradlew --console=plain "$@"
fi
exec ./gradlew --console=plain "$@"
