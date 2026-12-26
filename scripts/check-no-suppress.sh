#!/usr/bin/env bash
set -euo pipefail

if ! git rev-parse --verify HEAD >/dev/null 2>&1; then
  exit 0
fi

diff_output="$(git diff HEAD -- '*.kt' '*.kts' ':!**/CodeQualityArchitectureTest.kt' | grep -E '^\+[^+].*@(file:)?Suppress(Warnings)?\s*\(' | grep -v 'human-approved-suppress:' || true)"

if [[ -n "$diff_output" ]]; then
  echo "ERROR: New @Suppress / @file:Suppress / @SuppressWarnings annotation detected without '// human-approved-suppress:' marker:"
  echo "$diff_output"
  exit 1
fi
