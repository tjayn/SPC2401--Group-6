#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mvn -q -DskipTests package
exec java -cp target/classes ke.kyu.grade.evidence.EvidenceGenerator
