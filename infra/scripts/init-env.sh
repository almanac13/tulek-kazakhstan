#!/usr/bin/env bash
# Создаёт .env для локальной разработки со случайными паролями.
# В существующий .env только дописывает недостающие переменные.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
target="$root/.env"

random_hex() { od -An -N24 -tx1 /dev/urandom | tr -d ' \n'; }

add() {
  if ! grep -q "^$1=" "$target"; then
    echo "$1=$2" >> "$target"
    echo "Добавлено: $1"
  fi
}

umask 077
touch "$target"
add POSTGRES_DB mezun
add POSTGRES_USER mezun
add POSTGRES_PASSWORD "$(random_hex)"
add S3_ACCESS_KEY mezun-local
add S3_SECRET_KEY "$(random_hex)"
add S3_BUCKET mezun-files
add ACCESS_CODE_PEPPER "$(random_hex)"
echo "Готово: $target"
