#!/usr/bin/env bash
set -euo pipefail

BACKUP_DIR="${BACKUP_DIR:-/var/backups/shidong/mysql}"
RETENTION_DAYS="${RETENTION_DAYS:-7}"
DB_NAME="${DB_NAME:-biye}"
STAMP="$(date +%Y%m%d-%H%M%S)"
mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"

# 凭据放在 /root/.my.cnf 或运行用户的 ~/.my.cnf，权限 600，不写入仓库。
mysqldump --single-transaction --routines --triggers "$DB_NAME" | gzip -9 > "$BACKUP_DIR/${DB_NAME}-${STAMP}.sql.gz"
find "$BACKUP_DIR" -type f -name '*.sql.gz' -mtime "+${RETENTION_DAYS}" -delete
gzip -t "$BACKUP_DIR/${DB_NAME}-${STAMP}.sql.gz"

# 若安装 COS CLI，可在此后同步到私有 COS 桶，并在云端设置 30 天生命周期规则。
# /usr/local/bin/coscli cp "$BACKUP_DIR/${DB_NAME}-${STAMP}.sql.gz" "cos://YOUR_BUCKET/shidong-mysql/"
