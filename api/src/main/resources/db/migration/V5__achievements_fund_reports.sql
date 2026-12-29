create table achievements (
    id              uuid        primary key default uuidv7(),
    organization_id uuid        not null references organizations (id),
    user_id         uuid        not null references users (id),
    category        text        not null,
    year            integer     not null check (year between 1990 and 2100),
    title           text        not null,
    url             text        check (url ~* '^https?://'),
    hidden_at       timestamptz,
    created_at      timestamptz not null default now()
);
create index achievements_user_year_idx on achievements (user_id, year);

-- created_by и resolved_by без внешнего ключа, как actor_id в audit_log.
create table fund_campaigns (
    id              uuid        primary key default uuidv7(),
    organization_id uuid        not null references organizations (id),
    scope_type      text        not null check (scope_type in ('school', 'organization')),
    scope_id        uuid        not null,
    created_by      uuid        not null,
    title           text        not null,
    description     text        not null,
    goal_kzt        bigint      not null check (goal_kzt > 0),
    raised_kzt      bigint      not null default 0 check (raised_kzt >= 0),
    status          text        not null default 'active' check (status in ('active', 'completed')),
    -- День отчёта, на который верна собранная сумма.
    reported_at     date,
    created_at      timestamptz not null default now(),
    constraint fund_campaigns_raised_has_report check (raised_kzt = 0 or reported_at is not null),
    constraint fund_campaigns_organization_scope check (scope_type <> 'organization' or scope_id = organization_id)
);
create index fund_campaigns_scope_created_idx on fund_campaigns (scope_type, scope_id, created_at);

create table fund_interests (
    campaign_id uuid        not null references fund_campaigns (id),
    user_id     uuid        not null references users (id),
    comment     text,
    created_at  timestamptz not null default now(),
    primary key (campaign_id, user_id)
);
create index fund_interests_user_idx on fund_interests (user_id);

create table reports (
    id             uuid        primary key default uuidv7(),
    school_id      uuid        not null references schools (id),
    -- null после удаления аккаунта автора жалобы.
    reporter_id    uuid        references users (id),
    target_type    text        not null check (target_type in ('user', 'achievement')),
    target_id      uuid        not null,
    target_user_id uuid        not null references users (id),
    reason         text        not null,
    comment        text,
    status         text        not null default 'open' check (status in ('open', 'accepted', 'dismissed')),
    resolved_by    uuid,
    resolved_at    timestamptz,
    created_at     timestamptz not null default now(),
    constraint reports_no_self_report check (reporter_id <> target_user_id),
    constraint reports_resolved_complete
        check ((status = 'open') = (resolved_at is null) and (status = 'open') = (resolved_by is null))
);
create unique index reports_open_unique on reports (reporter_id, target_type, target_id) where status = 'open';
create index reports_school_status_idx on reports (school_id, status, created_at);
create index reports_target_user_idx on reports (target_user_id);

create index audit_log_created_idx on audit_log (created_at);
