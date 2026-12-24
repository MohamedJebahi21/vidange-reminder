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
