#!/usr/bin/env bash
set -euo pipefail

# Encrypted off-VPS PostgreSQL backup to OCI Object Storage via rclone + age.
# Required env vars:
#   AGE_PUBLIC_KEY   - age recipient public key (age1...)
#   OCI_REMOTE_PATH  - rclone remote:bucket/prefix (e.g. oci:androlling-backups/postgres)
# Optional env vars:
#   BACKUP_DIR       - local temp directory (default: /tmp/androlling-backups)
#   RETENTION_DAYS   - days to keep remote backups (default: 30)
#   PG_CONTAINER     - postgres container name (default: imdbselector-postgres)
#   PG_USER          - postgres user (default: imdb)
#   PG_DB            - postgres database (default: imdbselector)

: "${AGE_PUBLIC_KEY:?AGE_PUBLIC_KEY is required}"
: "${OCI_REMOTE_PATH:?OCI_REMOTE_PATH is required}"

BACKUP_DIR="${BACKUP_DIR:-/tmp/androlling-backups}"
RETENTION_DAYS="${RETENTION_DAYS:-30}"
PG_CONTAINER="${PG_CONTAINER:-imdbselector-postgres}"
PG_USER="${PG_USER:-imdb}"
PG_DB="${PG_DB:-imdbselector}"

mkdir -p "$BACKUP_DIR"
TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT_FILE="${BACKUP_DIR}/androlling-${TIMESTAMP}.sql.gz.age"

trap 'rm -f "$OUT_FILE"' EXIT

docker exec "$PG_CONTAINER" pg_dump -U "$PG_USER" -d "$PG_DB" --no-owner --no-acl \
  | gzip -9 \
  | age -r "$AGE_PUBLIC_KEY" -o "$OUT_FILE"

rclone copy "$OUT_FILE" "$OCI_REMOTE_PATH/"
rclone delete "$OCI_REMOTE_PATH" --min-age "${RETENTION_DAYS}d"

echo "Backup uploaded: $(basename "$OUT_FILE")"
