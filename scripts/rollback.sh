#!/usr/bin/env bash
# Goes back to the previous application image and checks health again.
set -euo pipefail
cd "$(dirname "$0")/.."

IMAGE="paylink-app"

if ! docker image inspect "$IMAGE:previous" >/dev/null 2>&1; then
  echo "No previous image found: nothing to roll back to." >&2
  exit 1
fi

docker tag "$IMAGE:previous" "$IMAGE:current"
docker compose up -d --no-build app
bash scripts/health-check.sh
echo "Rolled back to the previous image."
