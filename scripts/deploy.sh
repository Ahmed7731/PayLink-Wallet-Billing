#!/usr/bin/env bash
# Deploys the full stack locally with docker compose, checks health, rolls back on failure.
set -euo pipefail
cd "$(dirname "$0")/.."

IMAGE="paylink-app"

# 1. Keep the running version as "previous" so the rollback step has something to go back to.
if docker image inspect "$IMAGE:current" >/dev/null 2>&1; then
  docker tag "$IMAGE:current" "$IMAGE:previous"
  echo "Saved the running image as $IMAGE:previous"
else
  echo "No running image yet: this is the first deployment, rollback is not possible."
fi

# 2. Build the new version and start the stack.
docker compose up -d --build

# 3. Health check. If it fails, roll back.
if bash scripts/health-check.sh; then
  echo "Deployment succeeded: $(git rev-parse --short HEAD 2>/dev/null || echo unknown)"
else
  echo "Health check failed. Rolling back." >&2
  docker compose logs --tail=100 app || true
  bash scripts/rollback.sh
  exit 1
fi
