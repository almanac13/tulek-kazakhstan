# Mezun Kazakhstan

Закрытая платформа для выпускников лицеев. Правила проекта лежат в [CLAUDE.md](CLAUDE.md), принятые решения в [docs/decisions.md](docs/decisions.md).

Сейчас готов этап 2: коды лицеев, регистрация, вход и проверка заявок.

## Что установить

- Docker с Compose
- Java 25 (JDK), переменная `JAVA_HOME` указывает на неё
- Node.js 26

Maven ставить не нужно, его скачает `./mvnw`. На Windows выполняйте команды в WSL.

## Запуск с нуля

Команды выполняются из корня репозитория.

1. Создайте `.env` со случайными локальными паролями. Если `.env` уже есть, скрипт допишет только недостающее:

   ```bash
   infra/scripts/init-env.sh
   ```

2. Поднимите PostgreSQL, хранилище файлов и Mailpit:

   ```bash
   docker compose --env-file .env -f infra/compose.yaml up -d --wait
   ```

3. Запустите API. Миграции и вымышленные данные применятся сами:

   ```bash
   cd api && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
   ```

4. Во втором терминале запустите web:

   ```bash
   cd web && npm ci && npm run dev
   ```

5. Откройте <http://localhost:3000>. Состояние API видно на <http://localhost:3000/ru/status>.

## Пройти путь заявки руками

1. На главной нажмите «У меня есть код» и введите `LOCAL-TLP`.
2. Заполните форму с любым вымышленным email.
3. Откройте письмо в Mailpit: <http://localhost:8025>, перейдите по ссылке и подтвердите email.
4. Войдите: заявка на проверке.
5. В другом браузере или в приватном окне войдите как `ambassador@mezun.example` и подтвердите заявку.
6. Обновите страницу первого пользователя: доступ открыт, выдан MEZUN ID.

Коды для профиля `local`: `LOCAL-TLP`, `LOCAL-SMR`, `LOCAL-BRS`. Если сменить код в админке, прежний перестанет работать.

## Адреса

| Что | Адрес |
|---|---|
| Web | <http://localhost:3000> |
| Состояние API | <http://localhost:8080/actuator/health> |
| Документация API, только в профиле `local` | <http://localhost:8080/swagger-ui.html> |
| Письма (Mailpit) | <http://localhost:8025> |
| S3 | `http://localhost:8333` |

Если API работает по другому адресу, задайте для web переменную `API_INTERNAL_URL`.

## Вымышленные пользователи

Загружаются только в профиле `local`. Пароль у всех `mezun-local-2026`.

| Email | Статус | Роль |
|---|---|---|
| `super.admin@mezun.example` | approved | SUPER_ADMIN |
| `school.admin@mezun.example` | approved | SCHOOL_ADMIN, «Тулпар» |
| `staff.admin@mezun.example` | нет членства | SCHOOL_ADMIN, «Самрук» |
| `ambassador@mezun.example` | approved | AMBASSADOR |
| `approved@mezun.example` | approved | |
| `pending@mezun.example` | pending | |
| `rejected@mezun.example` | rejected | |
| `blocked@mezun.example` | blocked | |

## Проверки

API: формат, сборка и тесты. Нужен запущенный Docker, базу поднимет Testcontainers.

```bash
cd api && ./mvnw verify
```

Исправить формат Java:

```bash
cd api && ./mvnw spotless:apply
```

Web:

```bash
cd web && npm run lint && npm run typecheck && npm test && npm run build
```

Сквозные тесты. Сначала поднимите сервисы и API и соберите web:

```bash
cd e2e && npm ci && npx playwright install chromium && npm test
```

Типы из OpenAPI. Обновляйте после изменений API, CI сверяет их с кодом. API должен быть запущен:

```bash
cd web && npm run api:types
```

## Остановка

```bash
docker compose --env-file .env -f infra/compose.yaml down
```

Удалить и локальные данные, чтобы начать с чистой базы:

```bash
docker compose --env-file .env -f infra/compose.yaml down -v
```
