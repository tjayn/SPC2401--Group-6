#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mvn -q -DskipTests package
HOST="${GRADE_REGISTRY_HOST:-localhost}"
PORT="${GRADE_REGISTRY_PORT:-1099}"
THREADS="${GRADE_NOTIFIER_THREADS:-20}"
exec java \
  -Dgrade.registry.host="${HOST}" \
  -Dgrade.registry.port="${PORT}" \
  -Dgrade.notifier.threads="${THREADS}" \
  -cp target/classes ke.kyu.grade.client.LecturerClient "$@"