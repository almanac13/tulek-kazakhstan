-- author_id и created_by без внешнего ключа, как actor_id в audit_log: публикация лицея
-- остаётся и после удаления аккаунта автора.
create table news (
    id              uuid        primary key default uuidv7(),
    organization_id uuid        not null references organizations (id),
    scope_type      text        not null check (scope_type in ('school', 'organization')),
    scope_id        uuid        not null,
    author_id       uuid        not null,
    title           text        not null,
    body            text        not null,
    status          text        not null default 'draft' check (status in ('draft', 'published')),
    published_at    timestamptz,
    created_at      timestamptz not null default now(),
    constraint news_published_has_date check ((status = 'published') = (published_at is not null)),
    constraint news_organization_scope check (scope_type <> 'organization' or scope_id = organization_id)
);
create index news_scope_published_idx on news (scope_type, scope_id, published_at);

create table events (
    id              uuid        primary key default uuidv7(),
    organization_id uuid        not null references organizations (id),
    scope_type      text        not null check (scope_type in ('generation', 'school', 'organization')),
    scope_id        uuid        not null,
    title           text        not null,
    description     text        not null,
    starts_at       timestamptz not null,
    place           text        not null,
    -- null: мест сколько угодно.
    capacity        integer     check (capacity > 0),
    created_by      uuid        not null,
    cancelled_at    timestamptz,
    created_at      timestamptz not null default now(),
    constraint events_organization_scope check (scope_type <> 'organization' or scope_id = organization_id)
);
create index events_scope_starts_idx on events (scope_type, scope_id, starts_at);

create table event_rsvps (
    event_id   uuid        not null references events (id),
    user_id    uuid        not null references users (id),
    status     text        not null check (status in ('going', 'cancelled')),
    created_at timestamptz not null default now(),
    primary key (event_id, user_id)
);
create index event_rsvps_user_idx on event_rsvps (user_id);
