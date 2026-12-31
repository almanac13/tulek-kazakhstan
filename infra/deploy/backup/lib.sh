# Общие настройки. Хранилища rclone:
#   files    закрытый бакет с фото
#   vault    зашифрованные копии на этом сервере
#   offsite  те же зашифрованные копии на другом сервере, если он задан
set -eu
umask 077
export RCLONE_CONFIG=/dev/null
# Иначе недоступное хранилище держит rclone часами, и следующая ночная копия не начнётся.
export RCLONE_CONTIMEOUT=10s RCLONE_TIMEOUT=30s RCLONE_LOW_LEVEL_RETRIES=3 RCLONE_RETRIES=2

export RCLONE_CONFIG_FILES_TYPE=s3 RCLONE_CONFIG_FILES_PROVIDER=SeaweedFS
export RCLONE_CONFIG_FILES_ENDPOINT="$S3_ENDPOINT" RCLONE_CONFIG_FILES_REGION=us-east-1
export RCLONE_CONFIG_FILES_ACCESS_KEY_ID="$S3_ACCESS_KEY"
export RCLONE_CONFIG_FILES_SECRET_ACCESS_KEY="$S3_SECRET_KEY"

# rclone crypt шифрует и проверяет, что копию не подменили и не повредили.
export RCLONE_CONFIG_VAULT_TYPE=crypt RCLONE_CONFIG_VAULT_REMOTE=/backups
export RCLONE_CONFIG_VAULT_FILENAME_ENCRYPTION=off RCLONE_CONFIG_VAULT_DIRECTORY_NAME_ENCRYPTION=false
RCLONE_CONFIG_VAULT_PASSWORD="$(printf %s "$BACKUP_PASSPHRASE" | rclone obscure -)"
export RCLONE_CONFIG_VAULT_PASSWORD

if [ -n "${OFFSITE_S3_BUCKET:-}" ]; then
  export RCLONE_CONFIG_OFFSITE_TYPE=s3 RCLONE_CONFIG_OFFSITE_PROVIDER=Other
  export RCLONE_CONFIG_OFFSITE_ENDPOINT="$OFFSITE_S3_ENDPOINT"
  export RCLONE_CONFIG_OFFSITE_REGION="$OFFSITE_S3_REGION"
  export RCLONE_CONFIG_OFFSITE_ACCESS_KEY_ID="$OFFSITE_S3_ACCESS_KEY"
  export RCLONE_CONFIG_OFFSITE_SECRET_ACCESS_KEY="$OFFSITE_S3_SECRET_KEY"
fi

say() { echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) $*"; }
fail() { say "ОШИБКА: $*" >&2; exit 1; }
