#!/usr/bin/env bash
set -euo pipefail
umask 077
export PGHOST=127.0.0.1 PGUSER="$DB_USER" PGDATABASE=postgres PGPASSWORD="$DB_PASSWORD"
export BACKUP_DIR="$RUNNER_TEMP/drill" BACKUP_KEY_FILE="$RUNNER_TEMP/key" GNUPGHOME="$RUNNER_TEMP/gnupg"
mkdir -m700 "$GNUPGHOME"
openssl rand -hex 32 > "$BACKUP_KEY_FILE"
trap 'rm -f "$BACKUP_KEY_FILE"' EXIT
inventory(){
 psql -XAt -v ON_ERROR_STOP=1 <<'SQL'
select count(*) from users;
select count(*) from applications;
select count(*) from flyway_schema_history;
select user_id,id,encode(sha256(pdf_bytes),'hex') from resume_files order by id;
SQL
}
test "$(psql -XAtc 'select count(*) from resume_files')" -gt 0
before=$(inventory)
archive=$(bash ops/backup/snapshot.sh)
export PGDATABASE=cf_restore_drill
bash ops/backup/restore.sh "$archive"
test "$before" = "$(inventory)"
test "$(psql -XAtc 'select count(*) from sessions')" = 0
echo "RELEASE: encrypted restore verified including private PDF hashes and revoked sessions in $SECONDS seconds"
