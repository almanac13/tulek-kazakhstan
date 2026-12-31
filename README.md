# Mezun Kazakhstan

Закрытая платформа для выпускников лицеев. Правила проекта лежат в [CLAUDE.md](CLAUDE.md), принятые решения в [docs/decisions.md](docs/decisions.md).

Готовы все шесть этапов: вход и заявки, профили, список выпускников, роли, новости, ивенты, достижения, фонд, жалобы, блокировки, журнал действий и подготовка к пилоту. На сервер ничего не выложено.

- [docs/deploy.md](docs/deploy.md): запуск на сервере, копии и восстановление
- [docs/pilot-check.md](docs/pilot-check.md): результаты проверок перед пилотом
- [docs/access-matrix.md](docs/access-matrix.md): кто что может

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

## Запуск из IntelliJ IDEA

Кнопки запуска лежат в `.run`, IntelliJ находит их сама. Нужна версия с поддержкой Java 25, то есть 2025.2 или новее.

1. Откройте в IntelliJ корень репозитория, а не папку `api`.
2. Нажмите правой кнопкой на `api/pom.xml` и выберите «Add as Maven Project». Дождитесь окончания загрузки.
3. В `File → Project Structure → Project` выберите SDK 25. Если его нет, там же есть `Download JDK`.
4. Запустите Docker.
5. В списке запуска справа вверху по очереди выберите и запустите `1 Services`, `2 API` и `3 Web`. Перед `2 API` дождитесь, пока `1 Services` завершится.
6. Откройте <http://localhost:3000>.

Ошибка `UnsupportedClassVersionError` или `invalid target release` значит, что выбрана не Java 25, вернитесь к шагу 3.

`Stop services` останавливает базу, хранилище и почту, данные остаются. На Windows откройте проект из WSL.

## Пройти путь заявки руками

1. На главной нажмите «У меня есть код» и введите `LOCAL-TLP`.
2. Заполните форму с любым вымышленным email.
3. Откройте письмо в Mailpit: <http://localhost:8025>, перейдите по ссылке и подтвердите email.
4. Войдите: заявка на проверке.
5. В другом браузере или в приватном окне войдите как `ambassador@mezun.example` и подтвердите заявку.
6. Обновите страницу первого пользователя: доступ открыт, выдан MEZUN ID.

Коды для профиля `local`: `LOCAL-TLP`, `LOCAL-SMR`, `LOCAL-BRS`. Если сменить код в админке, прежний перестанет работать.

## Проверить профили и роли руками

1. Войдите как `approved@mezun.example`, откройте «Выпускники» и попробуйте фильтры.
2. В «Профиле» смените приватность и загрузите фото. Кнопка «Как меня видят другие» показывает результат.
3. У Айгуль Образцовой скрыт город «Тайноград». Войдите как `ambassador@mezun.example`: ни поиск, ни фильтр по нему её не находят.
4. Войдите как `super.admin@mezun.example` и откройте «Роли». Назначьте админом лицея любой новый email, приглашение придёт в Mailpit.

## Проверить новости и ивенты руками

1. Войдите как `school.admin@mezun.example`, откройте «Управление новостями» и сохраните новость без галочки «Опубликовать».
2. В приватном окне войдите как `pending@mezun.example`: черновика в «Новостях» нет. Опубликуйте его и обновите страницу.
3. Войдите как `ambassador@mezun.example` и создайте ивент с одним местом. Представитель выпуска видит в списке только свой выпуск.
4. Как `approved@mezun.example` нажмите «Пойду». Мест больше нет, представитель отметиться уже не может. «Не пойду» освобождает место.

## Первый главный админ на сервере

Пароль первого админа нигде не записывается: человек придумывает его сам по ссылке из письма.

1. Задайте в окружении API `BOOTSTRAP_ORGANIZATION_NAME`, `BOOTSTRAP_ORGANIZATION_DOMAIN` и `BOOTSTRAP_SUPER_ADMIN_EMAIL`. Почта и `WEB_BASE_URL` уже должны работать.
2. Запустите API. Он создаст организацию и отправит приглашение, ссылка действует 7 дней.
3. Человек открывает ссылку, создаёт аккаунт и входит. Остальных он назначает на странице «Роли».
4. Уберите `BOOTSTRAP_SUPER_ADMIN_EMAIL`. Если забыть, ничего не случится: пока в организации есть главный админ, настройка не действует.

Если письмо не дошло, исправьте почту, удалите строку из `role_invitations` и перезапустите API.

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

Образы и весь staging на вашем компьютере. Нужны свободные порты 80, 443 и 8025:

```bash
infra/deploy/smoke-test.sh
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
