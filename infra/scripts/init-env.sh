#!/usr/bin/env bash
# Создаёт .env для локальной разработки со случайными паролями.
# Существующий .env не перезаписывает.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
target="$root/.env"

if [[ -e "$target" ]]; then
  echo ".env уже существует, оставляю без изменений."
  exit 0
fi

random_hex() { od -An -N24 -tx1 /dev/urandom | tr -d ' \n'; }

umask 077
cat > "$target" <<ENV
POSTGRES_DB=mezun
POSTGRES_USER=mezun
POSTGRES_PASSWORD=$(random_hex)
S3_ACCESS_KEY=mezun-local
S3_SECRET_KEY=$(random_hex)
S3_BUCKET=mezun-files
ENV
echo "Создан $target"
