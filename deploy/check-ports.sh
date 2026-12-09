#!/usr/bin/env bash
# SEC-16 check on the rendered compose files (kit-ops-lint has no port check):
#  - prod/staging: data services (postgres, redis, garage, clamav, mailpit) publish NO port
#  - dev: every published port binds 127.0.0.1
# Usage: deploy/check-ports.sh            (exit 1 and the offending services on failure)
set -euo pipefail
cd "$(dirname "$0")/.."

DATA_SERVICES='["postgres","redis","garage","clamav","mailpit"]'
status=0

render() { .agent/scripts/kit-compose --env "$1" config --format json 2>/dev/null; }

for env in prod staging; do
  bad="$(render "$env" | jq -r --argjson data "$DATA_SERVICES" \
    '.services | to_entries[] | select(.key as $k | $data | index($k)) | select((.value.ports // []) | length > 0) | .key')"
  if [ -n "$bad" ]; then
    echo "SEC-16 [$env]: data service publishes a port: $bad" >&2
    status=1
  fi
done

bad="$(render dev | jq -r \
  '.services | to_entries[] | select(any((.value.ports // [])[]; (.host_ip // "") != "127.0.0.1")) | .key')"
if [ -n "$bad" ]; then
  echo "SEC-16 [dev]: port not bound to 127.0.0.1: $bad" >&2
  status=1
fi

[ "$status" -eq 0 ] && echo "SEC-16 ports OK (prod/staging: no data port; dev: 127.0.0.1 only)"
exit "$status"
