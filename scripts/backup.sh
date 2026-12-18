#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
ENV_FILE="${REPO_ROOT}/.env"

if [[ -f "${ENV_FILE}" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "${ENV_FILE}"
  set +a
fi

POSTGRES_USER="${POSTGRES_USER:-guildgain}"
POSTGRES_DB="${POSTGRES_DB:-guildgain}"
BACKUP_DIR="${BACKUP_DIR:-${REPO_ROOT}/backups}"
BACKUP_RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-14}"
TIMESTAMP="$(date -u +%Y%m%d_%H%M%S)"
BACKUP_FILE="${BACKUP_DIR}/guildgain_${TIMESTAMP}.sql.gz"

mkdir -p "${BACKUP_DIR}"

echo "[backup] Dumping database '${POSTGRES_DB}' to ${BACKUP_FILE}..."
docker compose -f "${REPO_ROOT}/docker-compose.yml" exec -T db \
  pg_dump -U "${POSTGRES_USER}" -d "${POSTGRES_DB}" --no-owner --no-acl \
  | gzip -9 > "${BACKUP_FILE}"

if [[ ! -s "${BACKUP_FILE}" ]]; then
  echo "[backup] ERROR: Backup file is empty: ${BACKUP_FILE}" >&2
  rm -f "${BACKUP_FILE}"
  exit 1
fi

gzip -t "${BACKUP_FILE}"
echo "[backup] Verified gzip integrity ($(du -h "${BACKUP_FILE}" | cut -f1))."

find "${BACKUP_DIR}" -maxdepth 1 -type f -name 'guildgain_*.sql.gz' -mtime +"${BACKUP_RETENTION_DAYS}" -delete
echo "[backup] Pruned backups older than ${BACKUP_RETENTION_DAYS} days."
echo "[backup] Done: ${BACKUP_FILE}"
