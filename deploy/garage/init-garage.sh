#!/usr/bin/env bash
# Idempotently initialize Garage single-node layout, employee-docs bucket, and access key (ADR-0018).
set -euo pipefail

CONTAINER="${GARAGE_CONTAINER:-}"
if [ -z "$CONTAINER" ]; then
  if [ -n "${GARAGE_PROJECT:-}" ]; then
    CONTAINER="${GARAGE_PROJECT}-garage-1"
  else
    CONTAINER="hrm-pig-garage-1"
  fi
fi
BUCKET="${S3_BUCKET_EMPLOYEE_DOCS:-employee-docs}"
KEY_NAME="${GARAGE_KEY_NAME:-hrm-app-key}"
CAPACITY="${GARAGE_CAPACITY:-1G}"

NODE_ID="$(docker exec "$CONTAINER" /garage node id -q | head -n1 | cut -d@ -f1)"
docker exec "$CONTAINER" /garage layout assign -z dc1 -c "$CAPACITY" "$NODE_ID" >/dev/null 2>&1 || true
VERSION="$(docker exec "$CONTAINER" /garage layout show | awk '/Current cluster layout version:/ {print $NF}')"
VERSION="${VERSION:-0}"
NEXT_VERSION="$((VERSION + 1))"
docker exec "$CONTAINER" /garage layout apply --version "$NEXT_VERSION" >/dev/null 2>&1 || true

docker exec "$CONTAINER" /garage bucket create "$BUCKET" >/dev/null 2>&1 || true
docker exec "$CONTAINER" /garage key create "$KEY_NAME" || true
docker exec "$CONTAINER" /garage bucket allow --read --write --owner "$BUCKET" --key "$KEY_NAME"
echo "Garage ready: container=$CONTAINER bucket=$BUCKET key=$KEY_NAME capacity=$CAPACITY"
