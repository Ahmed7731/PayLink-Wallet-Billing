#!/usr/bin/env bash
# Waits until the application reports UP. Usage: scripts/health-check.sh [url] [tries]
# Defaults can also be set with HEALTH_URL and HEALTH_TRIES (3 seconds between tries).
set -euo pipefail
URL="${1:-${HEALTH_URL:-http://localhost:8080/actuator/health}}"
TRIES="${2:-${HEALTH_TRIES:-40}}"
for i in $(seq 1 "$TRIES"); do
  if curl -fs "$URL" | grep -q '"status":"UP"'; then
    echo "Healthy: $URL"
    exit 0
  fi
  sleep 3
done
echo "Not healthy after $TRIES tries: $URL" >&2
exit 1
