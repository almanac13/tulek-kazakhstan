#!/usr/bin/env bash
# Собирает образы, поднимает весь staging на этом компьютере, проверяет его снаружи и удаляет.
# Имя проекта своё, настоящие данные не затрагиваются. Нужны свободные порты 80, 443 и 8025.
# С --no-build берёт готовые образы с меткой smoke.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")"

work="$(mktemp -d)"
export VERSION=smoke
compose() { docker compose -p mezun-smoke --env-file "$work/env" -f compose.yaml -f compose.staging.yaml "$@"; }
cleanup() {
  code=$?
  [ "$code" = 0 ] || compose logs --tail 60 || true
  compose down -v --remove-orphans > /dev/null 2>&1 || true
  rm -rf "$work"
  exit "$code"
}
trap cleanup EXIT

secret() { od -An -N24 -tx1 /dev/urandom | tr -d ' \n'; }
hash="$(docker run --rm caddy:2.11.9-alpine caddy hash-password --plaintext smoke)"
cat > "$work/env" <<ENV
STAGE=staging
SITE_DOMAIN=localhost
POSTGRES_PASSWORD=$(secret)
POSTGRES_ADMIN_PASSWORD=$(secret)
S3_SECRET_KEY=$(secret)
ACCESS_CODE_PEPPER=$(secret)
BACKUP_PASSPHRASE=$(secret)
MAIL_HOST=unused
MAIL_FROM=no-reply@mezun.example
STAGING_USER=smoke
STAGING_PASSWORD_HASH='$hash'
ENV

failed=0
expect() { # название, ожидаемое, полученное
  if [ "$2" = "$3" ]; then echo "ok    $1"; else echo "ОШИБКА $1: ожидалось «$2», получено «$3»"; failed=1; fi
}
site=https://localhost
curl_site() { curl --silent --insecure --user smoke:smoke --cookie "$work/jar" --cookie-jar "$work/jar" "$@"; }
code() { curl_site --output /dev/null --write-out '%{http_code}' "$@"; }
cookie() { awk -v name="$1" '$6 == name { print $7 }' "$work/jar"; }
change() { curl_site --header "X-XSRF-TOKEN: $(cookie XSRF-TOKEN)" --header 'Content-Type: application/json' "$@"; }

[ "${1:-}" = --no-build ] || compose build
compose up --detach --wait --wait-timeout 240 --no-build

expect "staging закрыт паролем" 401 \
  "$(curl --silent --insecure --output /dev/null --write-out '%{http_code}' $site/ru/login)"
expect "HTTP ведёт на HTTPS" "308 $site/ru" \
  "$(curl --silent --output /dev/null --write-out '%{http_code} %{redirect_url}' http://localhost/ru)"
headers="$(curl_site --head $site/ru/login | tr 'A-Z' 'a-z')"
for name in strict-transport-security content-security-policy x-content-type-options referrer-policy; do
  expect "заголовок $name" 1 "$(grep -c "^$name:" <<< "$headers")"
done
expect "страница через несколько web" "200 200 200 200" \
  "$(for _ in 1 2 3 4; do code $site/ru/login; echo; done | xargs)"

code $site/api/v1/auth/csrf > /dev/null
expect "вход" 204 "$(change --output /dev/null --write-out '%{http_code}' \
  --data '{"email":"approved@mezun.example","password":"mezun-local-2026"}' $site/api/v1/auth/login)"
expect "cookie сессии Secure и HttpOnly" "#HttpOnly_localhost TRUE" \
  "$(awk '$6 == "MEZUN_SESSION" { print $1, $4 }' "$work/jar")"
expect "фото" 204 "$(curl_site --request PUT --header "X-XSRF-TOKEN: $(cookie XSRF-TOKEN)" \
  --form "file=@../../e2e/fixtures/photo.jpg" --output /dev/null --write-out '%{http_code}' $site/api/v1/me/photo)"
expect "поиск" 200 "$(code "$site/ru/alumni?q=Smokename")"
expect "подделанный адрес не обходит лимит кодов" "400 400 400 400 400 429" \
  "$(for i in 1 2 3 4 5 6; do change --header "X-Forwarded-For: 10.9.8.$i" --output /dev/null \
      --write-out '%{http_code} ' --data '{"code":"WRONG"}' $site/api/v1/access-codes/verify; done | xargs)"

expect "письмо идёт в Mailpit" 202 "$(change --output /dev/null --write-out '%{http_code}' \
  --data '{"email":"pending@mezun.example","locale":"ru"}' $site/api/v1/auth/password/forgot)"
sleep 3
expect "письмо дошло" 1 "$(curl --silent http://localhost:8025/api/v1/messages | grep -o '"total":1,' | wc -l)"

compose exec -T backup backup
drill="$(compose exec -T backup restore --drill)"
echo "$drill"
expect "проверка копии" 1 "$(grep -c 'Пользователей: 8, заявок: 7, фото: 1' <<< "$drill")"
expect "живую базу копия не перезапишет" 1 \
  "$(compose exec -T backup restore 2>&1 | grep -c 'база mezun не пустая')"
expect "с чужим паролем копия не открывается" 1 \
  "$(compose exec -T -e BACKUP_PASSPHRASE=wrong backup restore --drill 2>&1 | grep -c 'не удалось расшифровать')"

logs="$(compose logs --no-log-prefix 2>&1)"
for value in $(grep -E 'PASSWORD=|KEY=|PEPPER=|PASSPHRASE=' "$work/env" | cut -d= -f2) \
  approved@mezun.example pending@mezun.example mezun-local-2026 Smokename "$(cookie MEZUN_SESSION)"; do
  if grep -qF -- "$value" <<< "$logs"; then echo "ОШИБКА в журналах есть секрет или личные данные"; failed=1; fi
done
exit "$failed"
