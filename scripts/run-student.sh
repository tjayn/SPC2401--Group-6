#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
HOST="${GRADE_REGISTRY_HOST:-localhost}"
PORT="${GRADE_REGISTRY_PORT:-1099}"
LEASE="${GRADE_LEASE_MILLIS:-120000}"
exec java \
  -Dgrade.registry.host="${HOST}" \
  -Dgrade.registry.port="${PORT}" \
  -Dgrade.lease.millis="${LEASE}" \
  -cp target/classes ke.kyu.grade.client.StudentClient "$@"
