-- Spring Session JDBC, схема из поставки библиотеки.
create table spring_session (
    primary_id            char(36) not null,
    session_id            char(36) not null,
    creation_time         bigint   not null,
    last_access_time      bigint   not null,
    max_inactive_interval int      not null,
    expiry_time           bigint   not null,
    principal_name        varchar(100),
    constraint spring_session_pk primary key (primary_id)
);
create unique index spring_session_ix1 on spring_session (session_id);
create index spring_session_ix2 on spring_session (expiry_time);
create index spring_session_ix3 on spring_session (principal_name);

create table spring_session_attributes (
    session_primary_id char(36)     not null,
    attribute_name     varchar(200) not null,
    attribute_bytes    bytea        not null,
    constraint spring_session_attributes_pk primary key (session_primary_id, attribute_name),
    constraint spring_session_attributes_fk foreign key (session_primary_id)
        references spring_session (primary_id) on delete cascade
);

-- Регистрация до подтверждения email. Пользователь и заявка появляются только
-- после перехода по ссылке, поэтому чужой адрес занять нельзя.
create table registrations (
    id              uuid        primary key default uuidv7(),
    email           text        not null,
    password_hash   text        not null,
    full_name       text        not null,
    generation_id   uuid        not null references generations (id),
    class_name      text,
    consent_version text        not null,
    token_hash      bytea       not null unique check (octet_length(token_hash) = 32),
    expires_at      timestamptz not null,
    created_at      timestamptz not null default now()
);
create index registrations_email_idx on registrations (lower(email));
create index registrations_expires_idx on registrations (expires_at);

create table password_resets (
    id         uuid        primary key default uuidv7(),
    user_id    uuid        not null references users (id),
    token_hash bytea       not null unique check (octet_length(token_hash) = 32),
    expires_at timestamptz not null
);
create index password_resets_user_idx on password_resets (user_id);

-- key_hash: HMAC от IP или email. Сами значения не хранятся.
create table rate_limit_attempts (
    id          uuid        primary key default uuidv7(),
    bucket      text        not null,
    key_hash    bytea       not null,
    occurred_at timestamptz not null default clock_timestamp()
);
create index rate_limit_attempts_idx on rate_limit_attempts (bucket, key_hash, occurred_at);
create index rate_limit_attempts_occurred_idx on rate_limit_attempts (occurred_at);

-- Блокировка аккаунта целиком. Нужна и для админов без членства.
create table account_blocks (
    user_id    uuid        primary key references users (id),
    blocked_by uuid        not null references users (id),
    blocked_at timestamptz not null default now(),
    constraint account_blocks_no_self_block check (blocked_by <> user_id)
);

-- Последний выданный номер MEZUN ID в выпуске.
alter table generations
    add column last_mezun_number integer not null default 0 check (last_mezun_number >= 0);

-- Время последней подачи: повторная заявка встаёт в конец очереди.
alter table memberships add column submitted_at timestamptz;
update memberships set submitted_at = created_at;
alter table memberships
    alter column submitted_at set default now(),
    alter column submitted_at set not null;
