#!/usr/bin/env bash
# Use an isolated, short-lived Compose project. No provider credentials.
set -euo pipefail
cd "$(dirname "$0")/../.."
unset PG_ADMIN_PASSWORD DB_PASSWORD CAREERFLOW_MFA_KEY
python3 ops/deploy/local-env.py
stack=(docker compose -p "cfcheck_${GITHUB_RUN_ID:-$$}_$$" --env-file .env.local)
cleanup(){
  "${stack[@]}" down -v --remove-orphans
  rm -f .env.local
}
trap cleanup EXIT
"${stack[@]}" config --quiet
"${stack[@]}" up -d --build
origin=http://127.0.0.1:18080
ready(){
  curl --fail --silent --show-error --retry 18 --retry-delay 3 --max-time 8 --retry-all-errors "$origin/health/ready" | grep -q '"UP"'
}
ready
curl -fsS "$origin/" | grep -q 'CareerFlow'
curl -fsS "$origin/offline.html" | grep -q 'Interview warm-up'
test "$(curl -sS -o /dev/null -w '%{http_code}' "$origin/api/v1/me")" = 401
test "$(docker inspect --format '{{.Config.User}}' "$("${stack[@]}" ps -q app)")" = '10001:10001'
sql(){
  "${stack[@]}" exec -T db psql -XAt -U postgres -d careerflow -v ON_ERROR_STOP=1 -c "$1"
}
test "$(sql 'select count(*) from flyway_schema_history where success')" -ge 14
test "$(sql "select rolsuper from pg_roles where rolname='careerflow_app'")" = f
sql "insert into announcements(id, body) values (gen_random_uuid(),'Temporary persistence check')"
"${stack[@]}" restart app
ready
test "$(sql "select count(*) from announcements where body='Temporary persistence check'")" = 1
echo 'Verified React assets, authenticated route protection, non-root Java, database permissions, Flyway and persistence after app restart.'
tmp=$(mktemp -d)
"${stack[@]}" cp app:/app/careerflow.jar "$tmp/stack.jar"
(
  set -a
  source .env.local
  set +a
  export DB_USER=careerflow_app JDBC_URL=jdbc:postgresql://127.0.0.1:55432/careerflow PORT=18081
  unset PG_ADMIN_PASSWORD
  exec java -Duser.home="$tmp" -jar "$tmp/stack.jar" --spring.profiles.active=local --server.address=127.0.0.1 --server.servlet.session.cookie.secure=false
) &
pid=$!
trap 'kill "$pid" 2>/dev/null || true; rm -rf "$tmp"; cleanup' EXIT
origin=http://127.0.0.1:18081
ready
HOME="$tmp" python3 tests/container_mail.py
