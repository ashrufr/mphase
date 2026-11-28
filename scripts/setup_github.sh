#!/usr/bin/env bash
# Create the GitHub repo under `ashrufr`, then push `main`.
# Requires a valid GitHub token: `gh auth login`  OR  `export GH_TOKEN=...`
set -euo pipefail

REPO="${1:-mphase}"
OWNER="ashrufr"

if ! command -v gh >/dev/null 2>&1; then
  echo "GitHub CLI 'gh' not found. Install it, then run 'gh auth login'." >&2
  exit 1
fi

if ! gh auth status >/dev/null 2>&1; then
  echo "Not authenticated. Run 'gh auth login' (or export GH_TOKEN=...) then re-run." >&2
  exit 1
fi

gh repo create "$OWNER/$REPO" \
  --public \
  --description "Android moon-phase widget: real moon, black-to-transparent blending, gradient, adjustable glow, dark-side controls" \
  --source . --remote origin --push

echo "Done: https://github.com/$OWNER/$REPO"
