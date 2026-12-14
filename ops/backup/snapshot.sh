#!/usr/bin/env bash
# PGHOST, PGUSER and PGDATABASE select the source. Use a private pgpass file.
set -euo pipefail
umask 077
: "${PGDATABASE:?}" "${BACKUP_DIR:?}" "${BACKUP_KEY_FILE:?}"
test -s "$BACKUP_KEY_FILE"
mkdir -p "$BACKUP_DIR"
file="$BACKUP_DIR/careerflow-$(date -u +%Y%m%dT%H%M%SZ).dump.gpg"
tmp=$(mktemp "$BACKUP_DIR/.snapshot-XXXXXXXX")
trap 'rm -f "$tmp"' EXIT
pg_dump --no-owner --no-acl -Fc | gpg --batch --pinentry-mode loopback --passphrase-file "$BACKUP_KEY_FILE" \
  --symmetric --cipher-algo AES256 --output - > "$tmp"
gpg --batch --pinentry-mode loopback --passphrase-file "$BACKUP_KEY_FILE" --decrypt "$tmp" | pg_restore --file=/dev/null
ln "$tmp" "$file"
# Prune only archives created by this routine after successful publication.
find "$BACKUP_DIR" -maxdepth 1 -type f -name 'careerflow-????????T??????Z.dump.gpg' -mmin +43200 -delete
echo "$file"
