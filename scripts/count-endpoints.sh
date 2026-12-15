#!/usr/bin/env bash
# Counts the operations (path + method) in the OpenAPI description. Fails below the minimum.
# Usage: scripts/count-endpoints.sh [url] [minimum]
set -euo pipefail
URL="${1:-http://localhost:8080/v3/api-docs}"
MIN="${2:-20}"
curl -fs "$URL" | python3 -c '
import json, sys
minimum = int(sys.argv[1])
spec = json.load(sys.stdin)
methods = {"get", "post", "put", "patch", "delete", "head", "options"}
count = sum(1 for item in spec.get("paths", {}).values() for m in item if m in methods)
print(f"Documented endpoints: {count} (minimum {minimum})")
sys.exit(0 if count >= minimum else 1)
' "$MIN"
