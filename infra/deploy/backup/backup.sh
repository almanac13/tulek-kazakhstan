#!/bin/sh
# Копия базы и фото в одном зашифрованном архиве.
. /usr/local/lib/backup-lib.sh

name="mezun-$(date -u +%Y%m%dT%H%M%SZ).tar"
work="$(mktemp -d /tmp/backup.XXXXXX)"
trap 'rm -rf "$work"' EXIT

# Сначала база, потом файлы: каждое фото из базы успеет попасть в архив.
# Сессии и счётчики попыток не нужны, а украденная копия не даст войти чужой сессией.
pg_dump --dbname mezun --format custom --no-owner --no-privileges \
  --exclude-table-data 'spring_session*' --exclude-table-data rate_limit_attempts \
  --file "$work/db.dump"
mkdir "$work/files"
rclone copy "files:$S3_BUCKET" "$work/files"

tar -C "$work" -cf "$work/$name" db.dump files
rclone copyto "$work/$name" "vault:$name"
say "Копия готова: $name, файлов $(ls "$work/files" | wc -l), $(wc -c < "$work/$name") байт"

if [ -n "${OFFSITE_S3_BUCKET:-}" ]; then
  rclone copy /backups "offsite:$OFFSITE_S3_BUCKET" --include 'mezun-*.tar.bin' \
    || fail "копия осталась только на этом сервере, другой не ответил"
  touch /backups/.offsite-sent
  rclone delete "offsite:$OFFSITE_S3_BUCKET" --include 'mezun-*.tar.bin' --min-age "${BACKUP_KEEP_DAYS}d"
  say "Копии отправлены на другой сервер"
else
  say "ВНИМАНИЕ: копии лежат только на этом сервере, заполните OFFSITE_S3_*"
fi
# Старые удаляются, только когда новая уже есть.
rclone delete /backups --include 'mezun-*.tar.bin' --min-age "${BACKUP_KEEP_DAYS}d"
