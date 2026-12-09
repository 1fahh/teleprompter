#!/usr/bin/env bash
# Runs the Gradle wrapper with the toolchain this project expects. Builds are serialized
# with flock so parallel agents in separate worktrees never run two Gradle builds at once.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
if [ -z "${JAVA_HOME:-}" ] || [ ! -x "${JAVA_HOME}/bin/java" ]; then
  JAVA_HOME="$(cd "$HOME" && mise where java@temurin-21.0.13.1+2.0.LTS)"
fi
export JAVA_HOME PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
cd "$ROOT"
exec flock /tmp/faah-recorder-gradle.lock ./gradlew --console=plain "$@"
