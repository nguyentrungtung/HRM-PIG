#!/usr/bin/env bash
# Zero-downtime single-host rolling deploy / rollback for staging and prod (ADR-0016, PLATFORM §4).
# Usage: [IMAGE_TAG=<tag>] bash deploy/deploy.sh [prod|staging]
set -euo pipefail
cd "$(dirname "$0")/.."

ENV="${1:-${DEPLOY_ENV:-prod}}"
case "$ENV" in
  prod|staging) ;;
  *)
    echo "ERROR: environment must be 'prod' or 'staging' (got '$ENV')" >&2
    exit 1
    ;;
esac

ENV_FILE="${ENV_FILE:-compose/.env.${ENV}}"
OVERLAY_FILE="compose/compose.${ENV}.yaml"
PROJECT_NAME="${COMPOSE_PROJECT_NAME:-hrm-pig-${ENV}}"
READINESS_TIMEOUT="${READINESS_TIMEOUT:-120}"
SKIP_PULL="${SKIP_PULL:-0}"
SMOKE_CHECK="${SMOKE_CHECK:-1}"
EXTRA_COMPOSE_FILE="${EXTRA_COMPOSE_FILE:-}"

[ -f "$ENV_FILE" ] || { echo "ERROR: missing env file '$ENV_FILE'" >&2; exit 1; }
[ -f "$OVERLAY_FILE" ] || { echo "ERROR: missing compose overlay '$OVERLAY_FILE'" >&2; exit 1; }

read_env_val() {
  local key="$1"
  awk -F= -v k="$key" '$1 == k { sub(/^[^=]*=/, ""); print; exit }' "$ENV_FILE" | tr -d '\r'
}

EFFECTIVE_IMAGE_TAG="${IMAGE_TAG:-$(read_env_val IMAGE_TAG)}"
EFFECTIVE_REDIS_PW="${REDIS_PASSWORD:-$(read_env_val REDIS_PASSWORD)}"
EFFECTIVE_DOMAIN="${APP_DOMAIN:-$(read_env_val APP_DOMAIN)}"

[ -n "$EFFECTIVE_IMAGE_TAG" ] || { echo "ERROR: IMAGE_TAG is required (set in $ENV_FILE or environment)" >&2; exit 1; }
[ -n "$EFFECTIVE_REDIS_PW" ] || { echo "ERROR: REDIS_PASSWORD is required in $ENV_FILE (SEC-16)" >&2; exit 1; }

export COMPOSE_PROJECT_NAME="$PROJECT_NAME"
export IMAGE_TAG="$EFFECTIVE_IMAGE_TAG"

compose_args=(-p "$PROJECT_NAME" -f compose.yaml -f "$OVERLAY_FILE")
if [ -n "$EXTRA_COMPOSE_FILE" ]; then
  compose_args+=(-f "$EXTRA_COMPOSE_FILE")
fi
compose_args+=(--env-file "$ENV_FILE")

dc() { docker compose "${compose_args[@]}" "$@"; }

container_state() {
  docker inspect -f '{{.State.Running}} {{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' "$1" 2>/dev/null || echo "false missing"
}

wait_healthy() {
  local cid="$1" timeout="$2" elapsed=0 state running health
  while [ "$elapsed" -lt "$timeout" ]; do
    state="$(container_state "$cid")"
    running="${state%% *}"
    health="${state#* }"
    if [ "$running" != "true" ]; then
      echo "ERROR: container $cid exited before becoming healthy (state: $state)" >&2
      return 1
    fi
    if [ "$health" = "unhealthy" ]; then
      echo "ERROR: container $cid became unhealthy" >&2
      return 1
    fi
    if [ "$health" = "healthy" ] || [ "$health" = "none" ]; then
      return 0
    fi
    sleep 2
    elapsed=$((elapsed + 2))
  done
  echo "ERROR: timed out after ${timeout}s waiting for container $cid to become healthy (last: $(container_state "$cid"))" >&2
  return 1
}

cleanup_new_containers() {
  local cid
  for cid in "$@"; do
    [ -n "$cid" ] || continue
    echo "--- Logs from failed container $cid ---" >&2
    docker logs --tail=40 "$cid" >&2 || true
    echo "--- Removing failed container $cid (keeping previous healthy container running) ---" >&2
    docker rm -f "$cid" >/dev/null 2>&1 || true
  done
}

roll_service() {
  local svc="$1" timeout="$2"
  local old_ids=() before_ids=() after_ids=() new_ids=()
  local id found old_id new_id

  while IFS= read -r id; do
    [ -n "$id" ] && old_ids+=("$id")
  done < <(dc ps -q "$svc")

  while IFS= read -r id; do
    [ -n "$id" ] && before_ids+=("$id")
  done < <(dc ps -a -q "$svc")

  if [ "${#old_ids[@]}" -eq 0 ]; then
    echo "[$svc] No running container found; starting fresh instance (tag=$EFFECTIVE_IMAGE_TAG)..."
    if ! dc up -d --no-deps "$svc"; then
      while IFS= read -r id; do
        found=0
        for old_id in "${before_ids[@]+"${before_ids[@]}"}"; do
          [ "$id" = "$old_id" ] && found=1 && break
        done
        [ "$found" -eq 0 ] && new_ids+=("$id")
      done < <(dc ps -a -q "$svc")
      cleanup_new_containers "${new_ids[@]+"${new_ids[@]}"}"
      return 1
    fi
    while IFS= read -r id; do
      [ -n "$id" ] && new_ids+=("$id")
    done < <(dc ps -q "$svc")
    for new_id in "${new_ids[@]+"${new_ids[@]}"}"; do
      if ! wait_healthy "$new_id" "$timeout"; then
        cleanup_new_containers "${new_ids[@]}"
        return 1
      fi
    done
    echo "[$svc] Fresh instance healthy."
    return 0
  fi

  echo "[$svc] Rolling update from ${#old_ids[@]} running container(s) to tag=$EFFECTIVE_IMAGE_TAG (scale=2)..."
  if ! dc up -d --no-deps --no-recreate --scale "$svc=2" "$svc"; then
    while IFS= read -r id; do
      found=0
      for old_id in "${before_ids[@]+"${before_ids[@]}"}"; do
        [ "$id" = "$old_id" ] && found=1 && break
      done
      [ "$found" -eq 0 ] && new_ids+=("$id")
    done < <(dc ps -a -q "$svc")
    cleanup_new_containers "${new_ids[@]+"${new_ids[@]}"}"
    return 1
  fi

  while IFS= read -r id; do
    [ -n "$id" ] && after_ids+=("$id")
  done < <(dc ps -a -q "$svc")

  for id in "${after_ids[@]}"; do
    found=0
    for old_id in "${before_ids[@]+"${before_ids[@]}"}"; do
      [ "$id" = "$old_id" ] && found=1 && break
    done
    [ "$found" -eq 0 ] && new_ids+=("$id")
  done

  if [ "${#new_ids[@]}" -eq 0 ]; then
    echo "ERROR: [$svc] scale=2 did not create a new container" >&2
    return 1
  fi

  for new_id in "${new_ids[@]}"; do
    if ! wait_healthy "$new_id" "$timeout"; then
      cleanup_new_containers "${new_ids[@]}"
      echo "ROLLBACK HINT: old $svc container(s) kept running. Fix or re-run: IMAGE_TAG=<previous_tag> bash deploy/deploy.sh $ENV" >&2
      return 1
    fi
  done

  echo "[$svc] New container(s) healthy; waiting 3s for Traefik pool swap..."
  sleep 3

  for old_id in "${old_ids[@]}"; do
    echo "[$svc] Stopping old container $old_id..."
    docker stop -t 15 "$old_id" >/dev/null
    docker rm -f "$old_id" >/dev/null
  done

  dc up -d --no-deps --no-recreate --scale "$svc=1" "$svc" >/dev/null
  echo "[$svc] Rolling update complete (tag=$EFFECTIVE_IMAGE_TAG)."
}

echo "=== Deploying hrm-pig ($ENV) · project=$PROJECT_NAME · tag=$EFFECTIVE_IMAGE_TAG ==="

if [ "$SKIP_PULL" != "1" ]; then
  echo "Pulling backend and frontend images..."
  dc pull backend frontend
fi

echo "Ensuring backing infrastructure services are up..."
infra_services=(postgres redis garage clamav traefik)
if [ "$ENV" = "staging" ]; then
  infra_services+=(mailpit)
fi
dc up -d --remove-orphans "${infra_services[@]}"

for svc in postgres redis garage traefik; do
  cid="$(dc ps -q "$svc" | head -n1 || true)"
  [ -n "$cid" ] || { echo "ERROR: infrastructure service '$svc' is not running" >&2; exit 1; }
  if ! wait_healthy "$cid" "$READINESS_TIMEOUT"; then
    echo "--- Logs from unhealthy infrastructure service $svc ($cid) ---" >&2
    docker logs --tail=40 "$cid" >&2 || true
    exit 1
  fi
done

roll_service backend "$READINESS_TIMEOUT"
roll_service frontend "$READINESS_TIMEOUT"

if [ "$SMOKE_CHECK" = "1" ]; then
  backend_cid="$(dc ps -q backend | head -n1 || true)"
  [ -n "$backend_cid" ] || { echo "ERROR: backend container missing after deploy" >&2; exit 1; }
  docker exec "$backend_cid" bash -c \
    'exec 3<>/dev/tcp/127.0.0.1/8080 && printf "GET /api/v1/health HTTP/1.0\r\n\r\n" >&3 && grep -q "200" <&3'
  if [ -n "${SMOKE_HTTPS_URL:-}" ]; then
    curl -fsS --max-time 10 "$SMOKE_HTTPS_URL" >/dev/null
  elif [ -n "$EFFECTIVE_DOMAIN" ] && [ "$EFFECTIVE_DOMAIN" != "localhost" ] && command -v curl >/dev/null 2>&1; then
    if ! curl -fsS --max-time 10 "https://${EFFECTIVE_DOMAIN}/api/v1/health" >/dev/null; then
      echo "WARN: external HTTPS check for https://${EFFECTIVE_DOMAIN}/api/v1/health did not succeed yet" >&2
    fi
  fi
  echo "Smoke check OK."
fi

echo "=== Deploy complete ($ENV · tag=$EFFECTIVE_IMAGE_TAG) ==="
