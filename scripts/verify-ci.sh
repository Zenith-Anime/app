#!/usr/bin/env bash
set -euo pipefail

repo_root="$(git rev-parse --show-toplevel)"
cd "$repo_root"

if [[ ! -x ./gradlew ]]; then
  chmod +x ./gradlew
fi

echo "==> Running CI verification (Verify & Test: ./gradlew check)..."
if command -v xvfb-run >/dev/null 2>&1; then
  xvfb-run --auto-servernum --server-args="-screen 0 1920x1080x24" ./gradlew check
else
  ./gradlew check
fi
