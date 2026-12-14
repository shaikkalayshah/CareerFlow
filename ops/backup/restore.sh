#!/usr/bin/env bash
# Restore only to a newly created isolated database. Never overwrite the original.
set -euo pipefail
umask 077
: "${PGDATABASE:?}" "${BACKUP_KEY_FILE:?}" "${1:?encrypted archive required}"
[[ "$PGDATABASE" =~ ^cf_restore_[a-z0-9_]+$ ]] || exit 2
# Check archive integrity before allowing SQL execution. Accept trusted snapshots only.
gpg --batch --pinentry-mode loopback --passphrase-file "$BACKUP_KEY_FILE" --decrypt "$1" >/dev/null
createdb "$PGDATABASE"
gpg --batch --pinentry-mode loopback --passphrase-file "$BACKUP_KEY_FILE" --decrypt "$1" |
 pg_restore --single-transaction --exit-on-error --no-owner --no-acl -d "$PGDATABASE"
psql -X -v ON_ERROR_STOP=1 <<'SQL'
begin;
delete from sessions;
delete from verification_tokens;
delete from login_devices;
update notices set mail_state='off' where mail_state='queued';
update notification_settings set email=false;
commit;
SQL
