-- Основа: организация, лицеи, пользователи, членство, роли, согласия, журнал.
-- Внешние ключи без каскадного удаления: порядок удаления аккаунта задаёт код.

create table organizations (
    id             uuid        primary key default uuidv7(),
    name           text        not null check (btrim(name) <> ''),
    domain         text        not null,
    branding       jsonb       not null default '{}',
    default_locale text        not null default 'ru' check (default_locale in ('ru', 'kk')),
    created_at     timestamptz not null default now()
);
create unique index organizations_domain_key on organizations (lower(domain));

create table schools (
    id              uuid        primary key default uuidv7(),
    organization_id uuid        not null references organizations (id),
    name            text        not null check (btrim(name) <> ''),
    city            text        not null,
    -- Входит в MEZUN ID, поэтому уникален для всей платформы.
    prefix          text        not null unique check (prefix ~ '^[A-Z]{2,5}$'),
    created_at      timestamptz not null default now()
);
create index schools_organization_id_idx on schools (organization_id);

create table generations (
    id              uuid        primary key default uuidv7(),
    school_id       uuid        not null references schools (id),
    graduation_year integer     not null check (graduation_year between 1990 and 2100),
    created_at      timestamptz not null default now(),
    unique (school_id, graduation_year)
);

create table access_codes (
    id         uuid        primary key default uuidv7(),
    school_id  uuid        not null references schools (id),
    -- HMAC-SHA-256, 32 байта. Сам код не хранится.
    code_hash  bytea       not null unique check (octet_length(code_hash) = 32),
    expires_at timestamptz not null,
    revoked_at timestamptz,
    created_at timestamptz not null default now()
);
-- У лицея не больше одного неотозванного кода.
create unique index access_codes_one_active_per_school
    on access_codes (school_id) where revoked_at is null;

create table users (
    id                uuid        primary key default uuidv7(),
    email             text        not null check (email like '%_@_%'),
    password_hash     text        not null,
    email_verified_at timestamptz,
    created_at        timestamptz not null default now()
);
create unique index users_email_key on users (lower(email));

create table memberships (
    id               uuid        primary key default uuidv7(),
    user_id          uuid        not null references users (id),
    generation_id    uuid        not null references generations (id),
    class_name       text,
    status           text        not null default 'pending'
                     check (status in ('pending', 'approved', 'rejected', 'blocked')),
    mezun_id         text        unique check (mezun_id ~ '^[A-Z]{2,5}-[0-9]{4}-[0-9]{4,}$'),
    reviewed_by      uuid        references users (id),
    reviewed_at      timestamptz,
    rejection_reason text,
    created_at       timestamptz not null default now(),
    unique (user_id, generation_id),
    constraint memberships_no_self_review check (reviewed_by <> user_id),
    constraint memberships_approved_complete
        check (status <> 'approved' or (mezun_id is not null and reviewed_at is not null)),
    constraint memberships_rejected_has_reason
        check (status <> 'rejected' or (reviewed_at is not null
               and rejection_reason is not null and btrim(rejection_reason) <> ''))
);
create index memberships_generation_status_idx on memberships (generation_id, status);

create table profiles (
    user_id    uuid        primary key references users (id),
    full_name  text        not null check (btrim(full_name) <> ''),
    city       text,
    job        text,
    about      text,
    skills     text[]      not null default '{}',
    contacts   jsonb       not null default '{}',
    -- Телефон, email и город скрыты, пока человек сам их не откроет.
    privacy    jsonb       not null
               default '{"showPhone": false, "showEmail": false, "showCity": false}',
    updated_at timestamptz not null default now()
);

create table role_assignments (
    user_id    uuid        not null references users (id),
    role       text        not null,
    scope_type text        not null,
    -- Ссылка на generations, schools или organizations в зависимости от scope_type.
    scope_id   uuid        not null,
    -- Пусто только у первого SUPER_ADMIN.
    granted_by uuid        references users (id),
    created_at timestamptz not null default now(),
    primary key (user_id, role, scope_type, scope_id),
    constraint role_assignments_role_matches_scope check (
        (role, scope_type) in (
            ('AMBASSADOR', 'generation'),
            ('SCHOOL_ADMIN', 'school'),
            ('SUPER_ADMIN', 'organization'))),
    constraint role_assignments_no_self_grant check (granted_by <> user_id),
    constraint role_assignments_granted_by_required
        check (granted_by is not null or role = 'SUPER_ADMIN')
);
create index role_assignments_scope_idx on role_assignments (scope_type, scope_id);

create table consents (
    id           uuid        primary key default uuidv7(),
    user_id      uuid        not null references users (id),
    consent_type text        not null check (consent_type in ('personal_data', 'age_18')),
    text_version text        not null,
    accepted_at  timestamptz not null default now(),
    unique (user_id, consent_type, text_version)
);

-- Личных данных здесь нет, только идентификаторы. actor_id без внешнего ключа:
-- запись должна пережить удаление аккаунта.
create table audit_log (
    id          uuid        primary key default uuidv7(),
    actor_id    uuid,
    action      text        not null,
    target_type text        not null,
    target_id   uuid        not null,
    scope_type  text        not null check (scope_type in ('generation', 'school', 'organization')),
    scope_id    uuid        not null,
    created_at  timestamptz not null default now()
);
create index audit_log_scope_created_idx on audit_log (scope_type, scope_id, created_at);
