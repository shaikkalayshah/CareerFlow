#!/usr/bin/env bash
# Validate an immutable candidate on loopback with a disposable PostgreSQL database.
set -euo pipefail
: "${JDBC_URL:?}" "${DB_USER:?}" "${DB_PASSWORD:?}" "${1:?candidate jar required}"
[[ "$JDBC_URL" == jdbc:postgresql://127.0.0.1:*/cf_stage_* ]] || exit 2
export PORT=18081 JOBICY_ENABLED=false JOBS_DEMO=false
java -jar "$1" --spring.profiles.active=staging --server.address=127.0.0.1 &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT
origin=http://127.0.0.1:18081
curl -fsS --max-time 5 --retry 12 --retry-delay 3 --retry-connrefused "$origin/health/ready" | grep -q '"UP"'
kill -0 "$pid"
test "$(curl -sS -o /dev/null -w '%{http_code}' "$origin/api/v1/me")" = 401
curl -fsS "$origin/" | grep -q CareerFlow
curl -fsS "$origin/offline.html" | grep -q 'Offline practice'
echo "Candidate verified on loopback."
