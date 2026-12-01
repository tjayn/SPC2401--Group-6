#!/usr/bin/env bash
set -euo pipefail
PORT="${GRADE_REGISTRY_PORT:-1099}"
echo "starting rmiregistry on port ${PORT}"
exec rmiregistry "${PORT}"