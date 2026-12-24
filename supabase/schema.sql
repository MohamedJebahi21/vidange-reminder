-- Exact standalone migration: fresh or existing Vidange Reminder projects.
-- Preserves rows. Apply this entire file in Supabase SQL Editor.
begin;

-- Vidange Reminder / Supabase schema
create extension if not exists "pgcrypto";

create table if not exists public.vehicles (
  id text primary key,
  user_id uuid references auth.users(id) on delete cascade not null,
  name text not null,
  brand text not null,
  model text not null,
  year text not null,
  fuel text not null check (fuel in ('Petrol','Diesel','Hybrid','Electric','LPG')),
  initial_mileage integer not null default 0 check (initial_mileage >= 0),
  current_mileage integer not null default 0 check (current_mileage >= 0),
  registration text,
  km_interval integer not null default 10000 check (km_interval > 0),
  month_interval integer not null default 6 check (month_interval > 0),
  oil_type text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (id, user_id)
);

create table if not exists public.maintenance_records (
  id text primary key,
  user_id uuid references auth.users(id) on delete cascade not null,
  vehicle_id text not null,
  date date not null,
  mileage integer not null check (mileage >= 0),
  oil_brand text,
  oil_type text,
  viscosity text,
  filter_replaced boolean not null default true,
  cost numeric(10,2) check (cost is null or cost >= 0),
  garage text,
  notes text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  foreign key (vehicle_id, user_id) references public.vehicles(id, user_id) on delete cascade
);

-- Safe upgrades for an existing installation created by an earlier schema version.
alter table public.vehicles add column if not exists initial_mileage integer not null default 0;
alter table public.vehicles add column if not exists updated_at timestamptz not null default now();
alter table public.maintenance_records add column if not exists updated_at timestamptz not null default now();

alter table public.vehicles enable row level security;
alter table public.maintenance_records enable row level security;
drop policy if exists "Users can manage their vehicles" on public.vehicles;
create policy "Users can manage their vehicles" on public.vehicles for all using (auth.uid() = user_id) with check (auth.uid() = user_id);
drop policy if exists "Users can manage their records" on public.maintenance_records;
create policy "Users can manage their records" on public.maintenance_records for all using (auth.uid() = user_id) with check (auth.uid() = user_id);
create index if not exists maintenance_records_vehicle_date_idx on public.maintenance_records(vehicle_id, date desc);
create index if not exists vehicles_user_idx on public.vehicles(user_id);
create index if not exists maintenance_records_user_idx on public.maintenance_records(user_id, date desc);

create or replace function public.set_updated_at()
returns trigger
language plpgsql
as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

drop trigger if exists vehicles_set_updated_at on public.vehicles;
create trigger vehicles_set_updated_at before update on public.vehicles
for each row execute function public.set_updated_at();

drop trigger if exists maintenance_records_set_updated_at on public.maintenance_records;
create trigger maintenance_records_set_updated_at before update on public.maintenance_records
for each row execute function public.set_updated_at();

-- Vidange Reminder authenticated, offline-first synchronization schema.
-- Safe to run after supabase/schema.sql, including on databases with pre-existing rows.

alter table public.vehicles
  add column if not exists revision bigint not null default 1,
  add column if not exists deleted_at timestamptz;

alter table public.maintenance_records
  add column if not exists revision bigint not null default 1,
  add column if not exists deleted_at timestamptz;

create table if not exists public.app_settings (
  user_id uuid primary key references auth.users(id) on delete cascade,
  settings jsonb not null default '{}'::jsonb check (jsonb_typeof(settings) = 'object'),
  revision bigint not null default 1 check (revision > 0),
  deleted_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.app_settings add column if not exists revision bigint not null default 1;
alter table public.app_settings add column if not exists deleted_at timestamptz;
alter table public.app_settings add column if not exists settings jsonb not null default '{}'::jsonb;

create index if not exists vehicles_user_revision_idx on public.vehicles(user_id, revision);
create index if not exists maintenance_user_revision_idx on public.maintenance_records(user_id, revision);
create index if not exists maintenance_vehicle_date_idx on public.maintenance_records(user_id, vehicle_id, date desc);

alter table public.vehicles enable row level security;
alter table public.maintenance_records enable row level security;
alter table public.app_settings enable row level security;

-- Upgrade older schemas: enforce tenant-safe vehicle relationships.
create unique index if not exists vehicles_id_user_unique on public.vehicles(id, user_id);
do $$
begin
  if not exists (select 1 from pg_constraint where conrelid = 'public.maintenance_records'::regclass and conname = 'maintenance_records_tenant_vehicle_fk') then
    alter table public.maintenance_records add constraint maintenance_records_tenant_vehicle_fk
      foreign key (vehicle_id, user_id) references public.vehicles(id, user_id) on delete cascade not valid;
  end if;
end;
$$;
alter table public.maintenance_records validate constraint maintenance_records_tenant_vehicle_fk;

-- Stable client IDs are scoped to an account. The same guest IDs may safely be
-- imported into another account without colliding with invisible tenant rows.
do $$
declare item record; pk_name text;
begin
  for item in select c.conname from pg_constraint c
    where c.conrelid = 'public.maintenance_records'::regclass
      and c.confrelid = 'public.vehicles'::regclass and c.contype = 'f'
      and cardinality(c.conkey) = 1
  loop
    execute format('alter table public.maintenance_records drop constraint %I', item.conname);
  end loop;
  select conname into pk_name from pg_constraint where conrelid = 'public.vehicles'::regclass
    and contype = 'p' and cardinality(conkey) = 1;
  if pk_name is not null then
    execute format('alter table public.vehicles drop constraint %I', pk_name);
    alter table public.vehicles add primary key (id, user_id);
  end if;
  select conname into pk_name from pg_constraint where conrelid = 'public.maintenance_records'::regclass
    and contype = 'p' and cardinality(conkey) = 1;
  if pk_name is not null then
    execute format('alter table public.maintenance_records drop constraint %I', pk_name);
    alter table public.maintenance_records add primary key (id, user_id);
  end if;
end;
$$;


-- Remove legacy permissive policies before installing the single owner policy.
do $$
declare p record;
begin
  for p in select schemaname, tablename, policyname from pg_policies
    where schemaname = 'public' and tablename in ('vehicles','maintenance_records','app_settings')
  loop
    execute format('drop policy %I on %I.%I', p.policyname, p.schemaname, p.tablename);
  end loop;
end;
$$;


drop policy if exists "Users can manage their vehicles" on public.vehicles;
drop policy if exists vehicles_owner_all on public.vehicles;
create policy vehicles_owner_all on public.vehicles
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

drop policy if exists "Users can manage their records" on public.maintenance_records;
drop policy if exists maintenance_records_owner_all on public.maintenance_records;
create policy maintenance_records_owner_all on public.maintenance_records
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

drop policy if exists app_settings_owner_all on public.app_settings;
create policy app_settings_owner_all on public.app_settings
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

revoke all on public.vehicles, public.maintenance_records, public.app_settings from anon, public;
revoke delete, truncate, references, trigger on public.vehicles, public.maintenance_records, public.app_settings from authenticated;
grant select, insert, update on public.vehicles, public.maintenance_records, public.app_settings to authenticated;

create or replace function public.set_sync_metadata()
returns trigger
language plpgsql
set search_path = public
as $$
begin
  if tg_op = 'UPDATE' and new.user_id is distinct from old.user_id then
    raise exception 'Record ownership is immutable' using errcode = '42501';
  end if;
  if tg_op = 'UPDATE' and tg_table_name <> 'app_settings' and (to_jsonb(new)->>'id') is distinct from (to_jsonb(old)->>'id') then
    raise exception 'Record identity is immutable' using errcode = '42501';
  end if;
  if tg_op = 'INSERT' then
    new.revision := 1;
    new.created_at := coalesce(new.created_at, now());
    new.updated_at := now();
  else
    new.revision := old.revision + 1;
    new.created_at := old.created_at;
    new.updated_at := now();
  end if;
  return new;
end;
$$;

drop trigger if exists vehicles_set_updated_at on public.vehicles;
drop trigger if exists vehicles_set_sync_metadata on public.vehicles;
create trigger vehicles_set_sync_metadata before insert or update on public.vehicles
  for each row execute function public.set_sync_metadata();

drop trigger if exists maintenance_records_set_updated_at on public.maintenance_records;
drop trigger if exists maintenance_records_set_sync_metadata on public.maintenance_records;
create trigger maintenance_records_set_sync_metadata before insert or update on public.maintenance_records
  for each row execute function public.set_sync_metadata();

drop trigger if exists app_settings_set_sync_metadata on public.app_settings;
create trigger app_settings_set_sync_metadata before insert or update on public.app_settings
  for each row execute function public.set_sync_metadata();

-- Serializes child writes with vehicle deletion. A vehicle tombstone also tombstones
-- history, so a second device never resurrects it from an old local cache.
create or replace function public.guard_maintenance_vehicle()
returns trigger language plpgsql set search_path = public as $$
declare parent_deleted timestamptz;
begin
  if new.deleted_at is null then
    select deleted_at into parent_deleted from public.vehicles
      where id = new.vehicle_id and user_id = new.user_id for share;
    if not found or parent_deleted is not null then
      raise exception 'The vehicle is missing or deleted; resolve its conflict first' using errcode = '23503';
    end if;
  end if;
  return new;
end;
$$;
drop trigger if exists maintenance_records_live_vehicle on public.maintenance_records;
create trigger maintenance_records_live_vehicle before insert or update on public.maintenance_records
  for each row execute function public.guard_maintenance_vehicle();

create or replace function public.cascade_vehicle_tombstone()
returns trigger language plpgsql set search_path = public as $$
begin
  if new.deleted_at is not null and old.deleted_at is null then
    update public.maintenance_records set deleted_at = new.deleted_at
      where vehicle_id = new.id and user_id = new.user_id and deleted_at is null;
  end if;
  return new;
end;
$$;
drop trigger if exists vehicles_cascade_tombstone on public.vehicles;
create trigger vehicles_cascade_tombstone after update on public.vehicles
  for each row execute function public.cascade_vehicle_tombstone();

-- Avoid exposing helper functions as callable public RPCs.
revoke all on function public.set_sync_metadata() from public, anon, authenticated;
revoke all on function public.guard_maintenance_vehicle() from public, anon, authenticated;
revoke all on function public.cascade_vehicle_tombstone() from public, anon, authenticated;

notify pgrst, 'reload schema';

commit;

-- Apply after cloud_sync. Existing rows are preserved. Inspect and repair any
-- legacy rows reported by VALIDATE before enabling the constraints in production.
begin;
alter table public.maintenance_records alter column cost type numeric(10,3);

do $$ begin
  if not exists (select 1 from pg_constraint where conname = 'vehicle_input_bounds' and conrelid = 'public.vehicles'::regclass) then
    alter table public.vehicles add constraint vehicle_input_bounds check (
      char_length(trim(name)) between 1 and 120 and char_length(trim(brand)) between 1 and 80
      and char_length(trim(model)) between 1 and 80 and char_length(coalesce(registration,'')) <= 40
      and initial_mileage between 0 and 10000000 and current_mileage between 0 and 10000000
      and km_interval between 500 and 100000 and month_interval between 1 and 120
    ) not valid;
  end if;
  if not exists (select 1 from pg_constraint where conname = 'record_input_bounds' and conrelid = 'public.maintenance_records'::regclass) then
    alter table public.maintenance_records add constraint record_input_bounds check (
      mileage between 0 and 10000000 and (cost is null or cost between 0 and 9999999.999)
      and char_length(coalesce(notes,'')) <= 4000 and char_length(coalesce(garage,'')) <= 200
      and char_length(coalesce(oil_brand,'')) <= 100 and char_length(coalesce(oil_type,'')) <= 100
      and char_length(coalesce(viscosity,'')) <= 40
    ) not valid;
  end if;
  if not exists (select 1 from pg_constraint where conname = 'settings_size_bound' and conrelid = 'public.app_settings'::regclass) then
    alter table public.app_settings add constraint settings_size_bound check (octet_length(settings::text) <= 16384) not valid;
  end if;
end $$;

-- Serialize service writes per vehicle before checking chronology. This also
-- prevents an electric vehicle from acquiring oil-change records.
create or replace function public.guard_maintenance_vehicle()
returns trigger language plpgsql set search_path = public as $$
declare parent_deleted timestamptz; parent_fuel text;
begin
  if new.deleted_at is null then
    select deleted_at, fuel into parent_deleted, parent_fuel from public.vehicles
      where id = new.vehicle_id and user_id = new.user_id for update;
    if not found or parent_deleted is not null or parent_fuel = 'Electric' then
      raise exception 'A live non-electric vehicle is required' using errcode = '23503';
    end if;
    if exists (select 1 from public.maintenance_records r
      where r.user_id = new.user_id and r.vehicle_id = new.vehicle_id and r.id <> new.id and r.deleted_at is null
      and ((r.date < new.date and r.mileage > new.mileage) or (r.date > new.date and r.mileage < new.mileage))) then
      raise exception 'Service mileage must follow date order' using errcode = '23514';
    end if;
  end if;
  return new;
end;
$$;
create or replace function public.guard_electric_vehicle()
returns trigger language plpgsql set search_path = public as $$
begin
  if new.fuel = 'Electric' and new.deleted_at is null and exists (
    select 1 from public.maintenance_records where user_id = new.user_id and vehicle_id = new.id and deleted_at is null
  ) then
    raise exception 'Remove oil-change history before changing to electric' using errcode = '23514';
  end if;
  return new;
end;
$$;
drop trigger if exists vehicles_guard_electric on public.vehicles;
create trigger vehicles_guard_electric before insert or update on public.vehicles
  for each row execute function public.guard_electric_vehicle();
revoke all on function public.guard_electric_vehicle() from public, anon, authenticated;
notify pgrst, 'reload schema';
commit;
