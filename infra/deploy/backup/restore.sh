#!/bin/sh
# Восстановление из копии.
#   restore --drill [имя]  проверка: временная база, сверка фото, всё удаляется. Сайт не затронут
#   restore --fetch        забирает копии с другого сервера, если этот новый
#   restore [имя]          настоящее восстановление, только в пустую базу
# Без имени берётся последняя копия. Имена показывает restore --list.
. /usr/local/lib/backup-lib.sh

drill=
case "${1:-}" in
  --list) rclone lsf vault: --include 'mezun-*.tar' | sort; exit ;;
  --fetch)
    [ -n "${OFFSITE_S3_BUCKET:-}" ] || fail "не заполнены OFFSITE_S3_*"
    rclone copy "offsite:$OFFSITE_S3_BUCKET" /backups --include 'mezun-*.tar.bin'
    exec restore --list ;;
  --drill) drill=1; shift ;;
esac
name="${1:-$(rclone lsf vault: --include 'mezun-*.tar' | sort | tail -1)}"
[ -n "$name" ] || fail "копий нет"

target=mezun
[ -z "$drill" ] || target="mezun_drill_$$"
work="$(mktemp -d /tmp/restore.XXXXXX)"
cleanup() {
  rm -rf "$work"
  [ -z "$drill" ] || dropdb --if-exists --force "$target"
}
trap cleanup EXIT
query() { psql --dbname "$target" --no-align --tuples-only --set ON_ERROR_STOP=1 --command "$1"; }

if [ -n "$drill" ]; then
  createdb --owner mezun "$target"
elif [ "$(query "select count(*) from pg_tables where schemaname = 'public'")" != 0 ]; then
  fail "база mezun не пустая, ничего не изменено. Порядок действий в docs/deploy.md"
fi

started=$(date +%s)
say "Восстанавливаем $name в базу $target"
rclone copyto "vault:$name" "$work/backup.tar" || fail "копию не удалось расшифровать"
tar -C "$work" -xf "$work/backup.tar"
rm "$work/backup.tar"
unpacked=$(date +%s)
pg_restore --dbname "$target" --no-owner --role mezun --exit-on-error --single-transaction "$work/db.dump"
restored=$(date +%s)

missing=0
for id in $(query "select id from files where orphaned_at is null"); do
  [ -s "$work/files/$id" ] || missing=$((missing + 1))
done
[ -n "$drill" ] || rclone copy "$work/files" "files:$S3_BUCKET"
finished=$(date +%s)

say "Миграция: $(query "select max(version::int) from flyway_schema_history where success and version is not null")"
say "Пользователей: $(query "select count(*) from users"), заявок: $(query "select count(*) from memberships"), фото: $(ls "$work/files" | wc -l)"
say "Время: расшифровка $((unpacked - started)) с, база $((restored - unpacked)) с, фото $((finished - restored)) с, всего $((finished - started)) с"
[ "$missing" = 0 ] || fail "в копии нет $missing фото, на которые ссылается база"
[ "$(query "select count(*) from users")" != 0 ] || fail "в копии нет пользователей"
say "Готово"
