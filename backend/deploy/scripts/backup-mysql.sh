#!/usr/bin/env bash
set -euo pipefail
umask 077

BACKUP_DIR="${BACKUP_DIR:-/var/backups/shidong/mysql}"
RETENTION_DAYS="${RETENTION_DAYS:-7}"
DB_NAME="${DB_NAME:-biye}"
BACKUP_UPLOAD_ENABLED="${BACKUP_UPLOAD_ENABLED:-false}"
COS_BUCKET="${COS_BUCKET:-shidong-mysql-backup-1333675094}"
COS_PREFIX="${COS_PREFIX:-shidong-mysql/}"
STAMP="$(date +%Y%m%d-%H%M%S)"
FINAL_FILE="${BACKUP_DIR}/${DB_NAME}-${STAMP}.sql.gz"
TEMP_FILE="${FINAL_FILE}.tmp"
SUCCESS_MARKER="${BACKUP_DIR}/.last-success"

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"

cleanup() {
  rm -f "$TEMP_FILE"
}
trap cleanup EXIT

# The timer runs as root and uses MySQL's local auth_socket account.
# Credentials are never placed in the repository or passed on the command line.
mysqldump --single-transaction --quick --routines --triggers \
  --default-character-set=utf8mb4 --skip-comments "$DB_NAME" | gzip -6 > "$TEMP_FILE"

gzip -t "$TEMP_FILE"
test "$(stat -c '%s' "$TEMP_FILE")" -gt 1024
mv "$TEMP_FILE" "$FINAL_FILE"
trap - EXIT

find "$BACKUP_DIR" -maxdepth 1 -type f -name "${DB_NAME}-*.sql.gz" \
  -mtime "+${RETENTION_DAYS}" -delete

if [[ "$BACKUP_UPLOAD_ENABLED" == "true" ]]; then
  if [[ ! -x /usr/local/bin/coscli || ! -f /root/.cos.yaml ]]; then
    echo "backup_cos_missing_configuration" >&2
    exit 1
  fi
  /usr/local/bin/coscli cp "$FINAL_FILE" "cos://${COS_BUCKET}/${COS_PREFIX}"
fi

printf '%s\n' "$(date +%s)" > "${SUCCESS_MARKER}.tmp"
mv "${SUCCESS_MARKER}.tmp" "$SUCCESS_MARKER"

printf '%s backup_ok file=%s bytes=%s sha256=%s\n' \
  "$(date --iso-8601=seconds)" "$FINAL_FILE" \
  "$(stat -c '%s' "$FINAL_FILE")" "$(sha256sum "$FINAL_FILE" | cut -d' ' -f1)"
