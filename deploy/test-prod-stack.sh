#!/usr/bin/env bash
# Automated local Docker verification for TASK-044 (AC2, AC3, AC4, AC5, AC6 + smoke HTTPS/health).
# Runs in an isolated Compose project (hrm-pig-prod-test) bound ONLY to 127.0.0.1:18080/18443.
set -euo pipefail
cd "$(dirname "$0")/.."

export COMPOSE_PROJECT_NAME="hrm-pig-prod-test"
HTTP_PORT=18080
HTTPS_PORT=18443

TMP_DIR="$(mktemp -d)"
ENV_TEST="$TMP_DIR/.env.test"
OVR_TEST="$TMP_DIR/override.yaml"
OVR_FAIL="$TMP_DIR/override-fail.yaml"
COOKIE_JAR="$TMP_DIR/cookies.txt"

dc() {
  docker compose -p "$COMPOSE_PROJECT_NAME" \
    -f compose.yaml -f compose/compose.prod.yaml -f "$OVR_TEST" \
    --env-file "$ENV_TEST" "$@"
}

cleanup() {
  local rc=$?
  echo "Cleaning up isolated stack ($COMPOSE_PROJECT_NAME)..."
  dc down -v --remove-orphans >/dev/null 2>&1 || true
  rm -rf "$TMP_DIR"
  exit "$rc"
}
trap cleanup EXIT

fail() {
  echo "FAIL: $*" >&2
  dc logs --tail=30 traefik >&2 2>/dev/null || true
  exit 1
}

pass() {
  echo "PASS: $*"
}

check_traefik_timeouts() {
  grep -Eq 'responseHeaderTimeout:\s*(3[0-9]{2}|[4-9][0-9]{2}|[0-9]{4,})s' deploy/traefik/dynamic.yml \
    || fail "dynamic.yml responseHeaderTimeout must be >= 300s (ADR-0023)"
  grep -Eq 'respondingTimeouts\.readTimeout=(3[0-9]{2}|[4-9][0-9]{2}|[0-9]{4,})s' compose/compose.prod.yaml \
    || fail "compose.prod.yaml readTimeout must be >= 300s (ADR-0023)"
  pass "TC-06: Traefik timeouts >= 300s"
}

check_ports_and_negative_case() {
  bash deploy/check-ports.sh >/dev/null || fail "deploy/check-ports.sh failed"
  local bad_ovr="$TMP_DIR/bad-ports.yaml"
  cat > "$bad_ovr" <<'EOF'
services:
  postgres:
    ports: ["127.0.0.1:15432:5432"]
EOF
  local bad
  bad="$(docker compose -p "${COMPOSE_PROJECT_NAME}-neg" \
    -f compose.yaml -f compose/compose.prod.yaml -f "$bad_ovr" \
    --env-file compose/.env.prod.example config --format json 2>/dev/null \
    | jq -r '.services | to_entries[] | select(.key != "traefik") | select((.value.ports // []) | length > 0) | .key')"
  [ "$bad" = "postgres" ] || fail "negative port check expected 'postgres' to be caught, got '$bad'"
  pass "TC-04: check-ports.sh positive and negative cases"
}

smoke_https_and_health() {
  local code body
  code="$(curl -ksS --resolve "localhost:${HTTPS_PORT}:127.0.0.1" -o "$TMP_DIR/health.json" -w "%{http_code}" "https://localhost:${HTTPS_PORT}/api/v1/health")"
  body="$(cat "$TMP_DIR/health.json")"
  [ "$code" = "200" ] || fail "HTTPS /api/v1/health expected 200, got $code ($body)"
  code="$(curl -ksS --resolve "localhost:${HTTPS_PORT}:127.0.0.1" -o /dev/null -w "%{http_code}" "https://localhost:${HTTPS_PORT}/")"
  [ "$code" = "200" ] || fail "HTTPS / expected 200, got $code"
  pass "TC-01 (local HTTPS): /api/v1/health and / return 200 over TLS"
}

check_http_redirect_and_security_headers() {
  local hdrs status loc hsts csp nosniff ref xfo
  hdrs="$(curl -sS --resolve "localhost:${HTTP_PORT}:127.0.0.1" -D - -o /dev/null "http://localhost:${HTTP_PORT}/")"
  status="$(printf '%s\n' "$hdrs" | awk 'NR==1 {print $2}')"
  loc="$(printf '%s\n' "$hdrs" | grep -i '^Location:' | tr -d '\r')"
  [ "$status" = "301" ] || fail "HTTP redirect expected 301, got $status"
  printf '%s' "$loc" | grep -qi 'https://' || fail "HTTP Location expected https://, got '$loc'"

  hdrs="$(curl -ksS --resolve "localhost:${HTTPS_PORT}:127.0.0.1" -D - -o /dev/null "https://localhost:${HTTPS_PORT}/")"
  hsts="$(printf '%s\n' "$hdrs" | grep -i '^Strict-Transport-Security:' | tr -d '\r' || true)"
  csp="$(printf '%s\n' "$hdrs" | grep -i '^Content-Security-Policy:' | tr -d '\r' || true)"
  nosniff="$(printf '%s\n' "$hdrs" | grep -i '^X-Content-Type-Options:' | tr -d '\r' || true)"
  ref="$(printf '%s\n' "$hdrs" | grep -i '^Referrer-Policy:' | tr -d '\r' || true)"
  xfo="$(printf '%s\n' "$hdrs" | grep -i '^X-Frame-Options:' | tr -d '\r' || true)"

  [ -n "$hsts" ] || fail "missing Strict-Transport-Security header"
  printf '%s' "$csp" | grep -q "script-src 'self'" || fail "CSP missing script-src 'self': $csp"
  printf '%s' "$csp" | grep -q "frame-ancestors 'none'" || fail "CSP missing frame-ancestors 'none': $csp"
  printf '%s' "$nosniff" | grep -qi 'nosniff' || fail "missing X-Content-Type-Options: nosniff"
  [ -n "$ref" ] || fail "missing Referrer-Policy header"
  printf '%s' "$xfo" | grep -qi 'DENY' || fail "missing X-Frame-Options: DENY ($xfo)"
  pass "TC-02: HTTP->HTTPS 301 and SEC-06 security headers"
}

check_content_preview_csp_and_cors() {
  local path hdrs csp xfo acao
  for path in \
    "/api/v1/documents/00000000-0000-0000-0000-000000000000/content" \
    "/api/v1/library-documents/00000000-0000-0000-0000-000000000000/content"; do
    hdrs="$(curl -ksS --resolve "localhost:${HTTPS_PORT}:127.0.0.1" -D - -o /dev/null -H "Origin: https://evil.example" "https://localhost:${HTTPS_PORT}${path}")"
    csp="$(printf '%s\n' "$hdrs" | grep -i '^Content-Security-Policy:' | tr -d '\r' || true)"
    xfo="$(printf '%s\n' "$hdrs" | grep -i '^X-Frame-Options:' | tr -d '\r' || true)"
    acao="$(printf '%s\n' "$hdrs" | grep -i '^Access-Control-Allow-Origin:' | tr -d '\r' || true)"
    printf '%s' "$csp" | grep -q "frame-ancestors 'self'" || fail "$path CSP missing frame-ancestors 'self': $csp"
    [ -z "$xfo" ] || fail "$path must strip X-Frame-Options, got: $xfo"
    ! printf '%s' "$acao" | grep -q '\*' || fail "$path must not return Access-Control-Allow-Origin: *"
  done
  pass "TC-07: /content preview CSP frame-ancestors 'self', no X-Frame-Options, no wildcard CORS"
}

check_forwarded_ip_and_activate_rate_limit() {
  local xsrf login_code sessions_json ip_list code got_429=0 dummy_pw
  dummy_pw="Test_$(openssl rand -hex 12)"
  curl -ksS --resolve "localhost:${HTTPS_PORT}:127.0.0.1" -c "$COOKIE_JAR" -b "$COOKIE_JAR" -o /dev/null "https://localhost:${HTTPS_PORT}/api/v1/auth/csrf"
  xsrf="$(awk '$6 == "XSRF-TOKEN" {print $7}' "$COOKIE_JAR" | tail -n1)"
  [ -n "$xsrf" ] || fail "failed to obtain XSRF-TOKEN cookie over HTTPS"

  login_code="$(curl -ksS --resolve "localhost:${HTTPS_PORT}:127.0.0.1" -c "$COOKIE_JAR" -b "$COOKIE_JAR" -o /dev/null -w "%{http_code}" \
    -X POST "https://localhost:${HTTPS_PORT}/api/v1/auth/login" \
    -H "Content-Type: application/json" \
    -H "X-XSRF-TOKEN: ${xsrf}" \
    -H "X-Forwarded-For: 1.2.3.4" \
    -d "{\"email\":\"${ADMIN_EMAIL}\",\"password\":\"${ADMIN_INITIAL_PASSWORD}\"}")"
  [ "$login_code" = "204" ] || fail "admin login with spoofed X-Forwarded-For expected 204, got $login_code"

  sessions_json="$(curl -ksS --resolve "localhost:${HTTPS_PORT}:127.0.0.1" -b "$COOKIE_JAR" "https://localhost:${HTTPS_PORT}/api/v1/auth/sessions")"
  ip_list="$(printf '%s' "$sessions_json" | jq -r '.[].ip' 2>/dev/null || true)"
  [ -n "$ip_list" ] || fail "could not read session IP list: $sessions_json"
  ! printf '%s\n' "$ip_list" | grep -qx '1.2.3.4' || fail "backend trusted spoofed X-Forwarded-For 1.2.3.4: $sessions_json"

  for _ in $(seq 1 8); do
    code="$(curl -ksS --resolve "localhost:${HTTPS_PORT}:127.0.0.1" -b "$COOKIE_JAR" -o /dev/null -w "%{http_code}" \
      -X POST "https://localhost:${HTTPS_PORT}/api/v1/auth/activate" \
      -H "Content-Type: application/json" \
      -H "X-XSRF-TOKEN: ${xsrf}" \
      -d "{\"token\":\"invalid-token\",\"password\":\"${dummy_pw}\"}")"
    if [ "$code" = "429" ]; then
      got_429=1
      break
    fi
  done
  [ "$got_429" -eq 1 ] || fail "/api/v1/auth/activate did not trigger 429 after 8 rapid requests"
  pass "TC-08: spoofed X-Forwarded-For ignored (session ip=$ip_list) and /activate rate limit returns 429"
}

check_rate_limit_and_actuator_blocked() {
  local path code got_429=0 dummy_pw
  dummy_pw="Test_$(openssl rand -hex 12)"
  for path in /actuator/health /actuator/health/readiness /actuator; do
    code="$(curl -ksS --resolve "localhost:${HTTPS_PORT}:127.0.0.1" -o /dev/null -w "%{http_code}" "https://localhost:${HTTPS_PORT}${path}")"
    [ "$code" = "404" ] || fail "$path expected 404 from Traefik, got $code"
  done

  for _ in $(seq 1 15); do
    code="$(curl -ksS --resolve "localhost:${HTTPS_PORT}:127.0.0.1" -o /dev/null -w "%{http_code}" \
      -X POST "https://localhost:${HTTPS_PORT}/api/v1/auth/login" \
      -H "Content-Type: application/json" \
      -d "{\"email\":\"rate-limit-test@example.com\",\"password\":\"${dummy_pw}\"}")"
    if [ "$code" = "429" ]; then
      got_429=1
      break
    fi
  done
  [ "$got_429" -eq 1 ] || fail "/api/v1/auth/login did not trigger 429 after 15 rapid requests"
  pass "TC-05: /actuator/** blocked (404) and /login rate limit returns 429"
}

check_documents_rate_limit() {
  local code got_429=0
  for _ in $(seq 1 40); do
    code="$(curl -ksS --resolve "localhost:${HTTPS_PORT}:127.0.0.1" -o /dev/null -w "%{http_code}" \
      "https://localhost:${HTTPS_PORT}/api/v1/documents/00000000-0000-0000-0000-000000000000/content")"
    if [ "$code" = "429" ]; then
      got_429=1
      break
    fi
  done
  [ "$got_429" -eq 1 ] || fail "/api/v1/documents/** did not trigger 429 after 40 rapid requests"
  pass "TC-09: /api/v1/documents/** rate limit (30 req/min/IP) returns 429"
}

check_rolling_deploy_preserves_old_on_failure() {
  local old_cid poll_log poller_pid rc=0 after_cid count bad_polls
  old_cid="$(dc ps -q backend | head -n1)"
  [ -n "$old_cid" ] || fail "missing running backend container before rolling failure test"

  cat > "$OVR_FAIL" <<EOF
services:
  traefik:
    ports: !override
      - "127.0.0.1:${HTTP_PORT}:80"
      - "127.0.0.1:${HTTPS_PORT}:443"
  clamav:
    entrypoint: ["sh", "-c", "sleep 3600"]
  backend:
    entrypoint: ["sleep", "60"]
    healthcheck:
      test: ["CMD", "false"]
      interval: 2s
      timeout: 1s
      retries: 2
      start_period: 0s
EOF

  poll_log="$TMP_DIR/polls.log"
  : > "$poll_log"
  (
    while true; do
      curl -ksS --resolve "localhost:${HTTPS_PORT}:127.0.0.1" --max-time 2 -o /dev/null -w "%{http_code}\n" "https://localhost:${HTTPS_PORT}/api/v1/health" >> "$poll_log" || echo "000" >> "$poll_log"
      sleep 0.5
    done
  ) &
  poller_pid=$!

  set +e
  ENV_FILE="$ENV_TEST" EXTRA_COMPOSE_FILE="$OVR_FAIL" SKIP_PULL=1 READINESS_TIMEOUT=20 SMOKE_CHECK=0 \
    bash deploy/deploy.sh prod >"$TMP_DIR/deploy-fail.log" 2>&1
  rc=$?
  set -e

  kill "$poller_pid" 2>/dev/null || true
  wait "$poller_pid" 2>/dev/null || true

  [ "$rc" -ne 0 ] || fail "deploy.sh must exit non-zero when new container fails healthcheck"
  after_cid="$(dc ps -q backend)"
  count="$(printf '%s\n' "$after_cid" | grep -c . || true)"
  [ "$count" -eq 1 ] || fail "expected 1 running backend container after failed deploy cleanup, got $count"
  [ "$after_cid" = "$old_cid" ] || fail "old backend container was replaced on failed deploy ($old_cid -> $after_cid)"
  bad_polls="$(grep -cv '^200$' "$poll_log" || true)"
  [ "$bad_polls" -eq 0 ] || fail "service dropped health requests during failed rolling deploy (non-200 count: $bad_polls)"

  # Verify idempotent healthy rolling update succeeds too
  ENV_FILE="$ENV_TEST" EXTRA_COMPOSE_FILE="$OVR_TEST" SKIP_PULL=1 READINESS_TIMEOUT=120 SMOKE_CHECK=1 \
    bash deploy/deploy.sh prod >"$TMP_DIR/deploy-ok.log" 2>&1 || fail "healthy rolling deploy failed: $(cat "$TMP_DIR/deploy-ok.log")"
  smoke_https_and_health
  pass "TC-03: failed rolling deploy cleans only failed container, preserves old with zero 5xx, and healthy rolling deploy succeeds"
}

check_traefik_timeouts
check_ports_and_negative_case

ADMIN_EMAIL="admin@hrm.local"
ADMIN_INITIAL_PASSWORD="Test_$(openssl rand -hex 12)"
ENC_KEY="$(openssl rand -base64 32)"
HMAC_KEY="$(openssl rand -base64 32)"
REID_KEY="$(openssl rand -base64 32)"
PG_PW="$(openssl rand -hex 16)"
APP_DB_PW="$(openssl rand -hex 16)"
REDIS_PW="$(openssl rand -hex 16)"
GARAGE_RPC="$(openssl rand -hex 32)"
GARAGE_ADMIN="$(openssl rand -hex 16)"
S3_DUMMY_SECRET="$(openssl rand -hex 32)"

cat > "$ENV_TEST" <<EOF
APP_ENV=prod
APP_DOMAIN=localhost
ACME_EMAIL=test@example.com
TRUSTED_PROXY_IPS=
REGISTRY=
IMAGE_TAG=local
APP_CPU_LIMIT=2.0
APP_MEMORY_LIMIT=1g
BACKEND_PORT=8080
FRONTEND_PORT=8081
POSTGRES_DB=hrm_test
POSTGRES_USER=hrm
POSTGRES_PASSWORD=${PG_PW}
APP_DB_PASSWORD=${APP_DB_PW}
APP_GROUP_NAME=Tập đoàn
REDIS_URL=
REDIS_PASSWORD=${REDIS_PW}
APP_CACHE_ENABLED=true
ADMIN_EMAIL=${ADMIN_EMAIL}
ADMIN_INITIAL_PASSWORD=${ADMIN_INITIAL_PASSWORD}
APP_COOKIE_SECURE=true
APP_SEED_DEMO=false
APP_SEED_PASSWORD=
APP_FIELD_ENC_KEY=${ENC_KEY}
APP_FIELD_HMAC_KEY=${HMAC_KEY}
APP_REID_KEY=${REID_KEY}
SMTP_HOST=localhost
SMTP_PORT=1025
SMTP_USERNAME=
SMTP_PASSWORD=
SMTP_AUTH=false
SMTP_STARTTLS=false
SMTP_FROM=HRM Test <no-reply@example.com>
APP_PUBLIC_URL=https://localhost
GARAGE_RPC_SECRET=${GARAGE_RPC}
GARAGE_ADMIN_TOKEN=${GARAGE_ADMIN}
GARAGE_CAPACITY=1G
S3_PUBLIC_ENDPOINT=
S3_ACCESS_KEY=GK000000000000000000000000
S3_SECRET_KEY=${S3_DUMMY_SECRET}
CLAMAV_ENABLED=false
DOC_MAX_FILE_SIZE=200MB
POSTGRES_PORT=5432
REDIS_PORT=6379
GARAGE_S3_PORT=3900
MAILPIT_UI_PORT=8025
SWAGGER_UI_PORT=8082
EOF

cat > "$OVR_TEST" <<EOF
services:
  traefik:
    ports: !override
      - "127.0.0.1:${HTTP_PORT}:80"
      - "127.0.0.1:${HTTPS_PORT}:443"
  clamav:
    entrypoint: ["sh", "-c", "sleep 3600"]
EOF

echo "Starting isolated prod stack ($COMPOSE_PROJECT_NAME)..."
ENV_FILE="$ENV_TEST" EXTRA_COMPOSE_FILE="$OVR_TEST" SKIP_PULL=1 READINESS_TIMEOUT=180 SMOKE_CHECK=1 \
  bash deploy/deploy.sh prod

# Confirm mailpit is disabled in prod
if [ -n "$(dc ps -a -q mailpit)" ]; then
  fail "mailpit must not run in prod"
fi

smoke_https_and_health
check_http_redirect_and_security_headers
check_content_preview_csp_and_cors
check_forwarded_ip_and_activate_rate_limit
check_rate_limit_and_actuator_blocked
check_documents_rate_limit
check_rolling_deploy_preserves_old_on_failure

echo "ALL TASK-044 PROD STACK CHECKS PASSED!"
