# Mezun Kazakhstan

Закрытая платформа для выпускников лицеев BIL. Человек регистрируется по коду лицея, его заявку проверяет представитель выпуска или админ, после этого открываются список выпускников, ивенты, достижения и фонд.

Главное правило продукта: **код лицея открывает только заявку, доступ даёт человек.**

## Стек

- `api/`: Java 25, Spring Boot 4.2, Maven, Spring Modulith, Spring Security, Spring Session JDBC, Spring Data JPA, Flyway, OpenAPI
- `web/`: Next.js 16 (App Router), TypeScript strict, Tailwind CSS, next-intl (ru, kk), Node.js 26
- База: PostgreSQL 18
- Файлы: S3-совместимое хранилище
- Локально: Docker Compose, Mailpit для писем
- Тесты: JUnit, Testcontainers, Playwright, k6

Перед созданием проекта проверь по официальной документации, что версии совместимы. Если Spring Boot 4.2 не поддерживается нужной библиотекой, возьми 4.1 и запиши причину в `docs/decisions.md`. Не добавляй Redis, Kafka, Kubernetes и микросервисы.

## Структура

```text
api/      Spring Boot, миграции Flyway
web/      Next.js
e2e/      Playwright и k6
infra/    Docker Compose, Caddy, скрипты копий
docs/     решения и инструкции
```

Модули API: `auth`, `organization`, `membership`, `profile`, `news`, `event`, `achievement`, `fund`, `file`, `moderation`, `audit`. Модули обращаются друг к другу через публичные сервисы, а не через чужие репозитории.

## Роли и доступ

Состояние членства: `pending`, `approved`, `rejected`, `blocked`.
Области: `generation`, `school`, `organization`.

| Кто | Что может |
|---|---|
| Гость | Ввести код, подать заявку, войти |
| `pending` | Читать новости своего лицея и общие, видеть ивенты, заполнять свой профиль |
| `approved` | Видеть выпускников своего лицея, отмечаться на ивентах, добавлять достижения, откликаться на проекты фонда |
| `AMBASSADOR` | Права `approved`, проверка заявок и создание ивентов только своего выпуска |
| `SCHOOL_ADMIN` | Код, заявки, новости, ивенты, фонд и жалобы только своего лицея |
| `SUPER_ADMIN` | Вся организация, лицеи и назначение ролей |

- Гость и `pending` не хранятся как роли.
- `rejected` видит причину отказа и может подать заявку снова. `blocked` не имеет доступа ни к чему.
- Проверяй статус, роль и область на сервере в каждом запросе. Скрытая кнопка не считается защитой.
- На запрос чужого объекта отвечай 404, чтобы не раскрывать его существование.
- Никто не может подтвердить собственную заявку или выдать роль выше своей.

## База данных

- `organizations`: id, name, domain, branding, default_locale
- `schools`: id, organization_id, name, city, prefix
- `generations`: id, school_id, graduation_year
- `access_codes`: id, school_id, code_hash, expires_at, revoked_at
- `users`: id, email, password_hash, email_verified_at
- `memberships`: id, user_id, generation_id, class_name, status, mezun_id, reviewed_by, reviewed_at, rejection_reason
- `profiles`: user_id, full_name, city, job, about, skills, contacts, privacy
- `role_assignments`: user_id, role, scope_type, scope_id, granted_by
- `news`: id, organization_id, scope_type, scope_id, author_id, title, body, status, published_at
- `events`: id, organization_id, scope_type, scope_id, title, description, starts_at, place, capacity, created_by
- `event_rsvps`: event_id, user_id, status, created_at
- `achievements`: id, organization_id, user_id, category, year, title, url, hidden_at
- `fund_campaigns`: id, organization_id, scope_type, scope_id, title, description, goal_kzt, raised_kzt, status, reported_at
- `fund_interests`: campaign_id, user_id, comment, created_at
- Служебные: `files`, `reports`, `alumni_imports`, `consents`, `audit_log`

Правила:

- Ключи UUID, время `timestamptz` в UTC, деньги целым числом тенге.
- Уникальность: email без учёта регистра, `mezun_id`, `school_id + graduation_year`, `user_id + generation_id`, `event_id + user_id`, `campaign_id + user_id`.
- Индексы: `scope_type + scope_id + дата`, `generation_id + status`.
- Схему меняет только Flyway. Применённую миграцию не редактируй, добавляй новую.
- MEZUN ID вида `KNT-2024-0042` выдаётся при подтверждении. Два одновременных подтверждения не должны получить один номер.
- Лимит мест на ивенте не должен превышаться при одновременных запросах.

## API

Префикс `/api/v1`, ошибки в формате Problem Details, списки с постраничной выдачей.

```text
POST   /access-codes/verify
POST   /auth/register | /auth/verify-email | /auth/login | /auth/logout
POST   /auth/password/forgot | /auth/password/reset
GET    /me
PATCH  /me/profile
GET    /me/export
DELETE /me
GET    /schools/{id}/alumni
GET    /news
GET    /events
PUT    /events/{id}/rsvp
GET    /achievements
POST   /achievements
GET    /campaigns
PUT    /campaigns/{id}/interest
POST   /reports
GET    /admin/memberships?status=pending
POST   /admin/memberships/{id}/decision
POST   /admin/schools/{id}/access-codes
```

Остальные маршруты админки проектируй в том же стиле. Типы для `web/` генерируй из OpenAPI.

## Безопасность и личные данные

- Вход через серверную сессию в cookie с HttpOnly, Secure (кроме localhost) и SameSite=Lax. Защита от CSRF включена.
- Пароли: Argon2id, минимум 10 символов.
- Код лицея: случайный, в базе только HMAC-SHA-256 с секретом `ACCESS_CODE_PEPPER`. Новый код показывается админу один раз, старый сразу отключается.
- Не больше 5 неверных кодов за 15 минут с одного IP. Лимиты также на вход и сброс пароля.
- При регистрации код проверяется повторно.
- Регистрация и сброс пароля не раскрывают, есть ли такой email.
- После блокировки, смены роли или пароля старые сессии завершаются.
- Телефон, email и город скрыты по умолчанию. Скрытые поля API не возвращает вообще.
- Регистрация только для людей от 18 лет.
- Согласие хранится с версией текста и временем. Текст согласия помечай как черновик до проверки юристом.
- Фото: до 5 МБ, JPEG, PNG или WebP. Проверяй содержимое файла, удаляй метаданные, храни в закрытом бакете.
- В `audit_log` записывай решения по заявкам, смену ролей и кодов, блокировки. Не пиши в логи пароли, коды, токены и личные данные.
- Секреты только в переменных окружения. В репозитории лежит `.env.example` без значений.
- В local, тестах и staging используй только вымышленных людей.

## Интерфейс

- Разделы: Новости, Мой лицей, Ивенты, Фонд, Достижения, Профиль. Админка видна только ролям с доступом.
- Цвета: бирюзовый `#08728a`, красный `#d3292b`, солнечный `#ffc93c`, белый фон. Шрифт Onest.
- Сначала телефон: всё работает от 360 px. Контраст WCAG 2.2 AA, управление с клавиатуры.
- У каждой страницы есть состояния загрузки, пустого списка и ошибки.
- Все тексты лежат в файлах переводов. Казахские тексты отмечай для проверки носителем языка.
- Не используй официальный логотип BIL.

## Не делать в MVP

Онлайн-платежи, чаты, мобильное приложение, вакансии, менторство, доступ для учеников. Фонд показывает проекты и собирает отклики «Хочу помочь», денег он не принимает.

## Как работать

- Делай только текущий этап. Сначала короткий план, затем код.
- Если требование неясно и влияет на безопасность, данные или схему базы, спроси. Мелочи решай сам и записывай в `docs/decisions.md`.
- Для каждой функции с доступом пиши тесты: разрешённая роль, чужой лицей, `pending`, `blocked`, гость.
- Репозитории проверяй на настоящей PostgreSQL через Testcontainers, не на H2.
- Этап готов, когда проходят сборка, линтеры и все тесты. Не отключай тест ради зелёного результата.
- В конце этапа напиши: что сделано, как проверить вручную, что осталось. Не говори, что тесты прошли, если не запускал их.
- Не делай push и не выкладывай на сервер без моей просьбы.
