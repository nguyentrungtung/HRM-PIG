#!/usr/bin/env bash
# SEC-16 check on the rendered compose files (kit-ops-lint has no port check):
#  - prod/staging: ONLY traefik may publish ports, and ONLY ports 80 and 443
#  - dev: every published port binds 127.0.0.1
# Usage: deploy/check-ports.sh            (exit 1 and the offending services on failure)
set -euo pipefail
cd "$(dirname "$0")/.."

status=0

render() { .agent/scripts/kit-compose --env "$1" config --format json 2>/dev/null; }

for env in prod staging; do
  rendered="$(render "$env")"
  bad="$(printf '%s' "$rendered" | jq -r \
    '.services | to_entries[] | select(.key != "traefik") | select((.value.ports // []) | length > 0) | .key')"
  if [ -n "$bad" ]; then
    echo "SEC-16 [$env]: non-traefik service publishes a port: $bad" >&2
    status=1
  fi
  bad_traefik="$(printf '%s' "$rendered" | jq -r \
    '.services.traefik.ports // [] | .[] | select(((.published | tostring) != "80") and ((.published | tostring) != "443")) | .published')"
  if [ -n "$bad_traefik" ]; then
    echo "SEC-16 [$env]: traefik publishes disallowed port(s): $bad_traefik (only 80 and 443 allowed)" >&2
    status=1
  fi
  traefik_ports="$(printf '%s' "$rendered" | jq -r '[.services.traefik.ports // [] | .[] | (.published | tostring)] | sort | join(",")')"
  if [ "$traefik_ports" != "443,80" ]; then
    echo "SEC-16 [$env]: traefik must publish ports 80 and 443 (got: ${traefik_ports:-none})" >&2
    status=1
  fi
done

bad="$(render dev | jq -r \
  '.services | to_entries[] | select(any((.value.ports // [])[]; (.host_ip // "") != "127.0.0.1")) | .key')"
if [ -n "$bad" ]; then
  echo "SEC-16 [dev]: port not bound to 127.0.0.1: $bad" >&2
  status=1
fi

[ "$status" -eq 0 ] && echo "SEC-16 ports OK (prod/staging: only traefik 80/443; dev: 127.0.0.1 only)"
exit "$status"
