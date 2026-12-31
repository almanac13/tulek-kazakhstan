-- Вымышленные выпускники для нагрузочной проверки: 3000 человек в трёх лицеях из db/local.
-- Только для локального запуска и staging. На любой другой базе скрипт остановится.
\set ON_ERROR_STOP on
begin;
do $$
begin
  if not exists (select 1 from organizations where domain = 'mezun.example')
     or exists (select 1 from users where email not like '%@mezun.example') then
    raise exception 'Здесь есть не только вымышленные люди, данные не добавлены';
  end if;
end $$;

create temp table load_people as
select n,
       ('00000000-0000-7000-9000-' || lpad(n::text, 12, '0'))::uuid as user_id,
       (select id from generations order by id offset n % 9 limit 1) as generation_id
from generate_series(1, 3000) n;

-- Пароль тот же, что у остальных вымышленных людей.
insert into users (id, email, password_hash, email_verified_at)
select user_id, 'load-' || n || '@mezun.example',
       (select password_hash from users where email = 'approved@mezun.example'), now()
from load_people
on conflict do nothing;

insert into profiles (user_id, full_name, city, job, industry, about, skills, privacy)
select user_id, 'Нагрузка Тестовая ' || n, 'Вымышленск', 'Профессия ' || n % 50,
       (array['it', 'education', 'medicine'])[1 + n % 3], repeat('Вымышленный текст. ', 20),
       array['Навык ' || n % 30, 'Навык ' || n % 7],
       jsonb_build_object('showPhone', false, 'showEmail', false, 'showCity', n % 2 = 0)
from load_people
on conflict do nothing;

insert into memberships (user_id, generation_id, class_name, status, mezun_id, reviewed_at)
select user_id, generation_id, '11A', 'approved', 'LOD-2024-' || lpad(n::text, 4, '0'), now()
from load_people
on conflict do nothing;

insert into news (organization_id, scope_type, scope_id, author_id, title, body, status, published_at)
select s.organization_id, 'school', s.id, '00000000-0000-7000-8300-000000000001',
       'Нагрузочная новость ' || n, repeat('Вымышленный текст новости. ', 60), 'published',
       now() - n * interval '1 hour'
from schools s, generate_series(1, 200) n;

insert into events (organization_id, scope_type, scope_id, created_by, title, description, starts_at, place)
select s.organization_id, 'school', s.id, '00000000-0000-7000-8300-000000000001',
       'Нагрузочный ивент ' || n, 'Вымышленное описание.', now() + n * interval '1 day', 'Актовый зал'
from schools s, generate_series(1, 40) n;

insert into achievements (organization_id, user_id, category, year, title)
select '00000000-0000-7000-8000-000000000001', user_id, 'science', 2024, 'Вымышленное достижение ' || n
from load_people where n % 3 = 0;
commit;
analyze;
