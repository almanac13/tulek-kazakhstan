-- Файлы в закрытом бакете, ключ объекта равен id. orphaned_at стоит, пока файл ни к чему
-- не привязан: такие объекты удаляет фоновая задача, строка исчезает только после объекта.
create table files (
    id           uuid        primary key default uuidv7(),
    content_type text        not null,
    size_bytes   integer     not null check (size_bytes > 0),
    created_at   timestamptz not null default now(),
    orphaned_at  timestamptz default now()
);
create index files_orphaned_idx on files (orphaned_at) where orphaned_at is not null;

alter table profiles
    add column industry text,
    add column photo_id uuid unique references files (id);

-- Кто принял решение: id остаётся и после удаления аккаунта этого человека, как в audit_log.
alter table memberships drop constraint memberships_reviewed_by_fkey;
alter table role_assignments drop constraint role_assignments_granted_by_fkey;
alter table account_blocks drop constraint account_blocks_blocked_by_fkey;

-- Приглашение на роль для тех, у кого ещё нет аккаунта. invited_by пуст только
-- у приглашения первого SUPER_ADMIN.
create table role_invitations (
    id         uuid        primary key default uuidv7(),
    email      text        not null,
    role       text        not null,
    scope_type text        not null,
    scope_id   uuid        not null,
    invited_by uuid,
    token_hash bytea       not null unique check (octet_length(token_hash) = 32),
    expires_at timestamptz not null,
    created_at timestamptz not null default now(),
    -- AMBASSADOR назначают только из подтверждённых выпускников, приглашение ему не нужно.
    constraint role_invitations_role_matches_scope check (
        (role, scope_type) in (('SCHOOL_ADMIN', 'school'), ('SUPER_ADMIN', 'organization'))),
    constraint role_invitations_invited_by_required
        check (invited_by is not null or role = 'SUPER_ADMIN')
);
create unique index role_invitations_unique on role_invitations (lower(email), role, scope_id);
create index role_invitations_expires_idx on role_invitations (expires_at);
