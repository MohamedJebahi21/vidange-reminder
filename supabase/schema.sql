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
  current_mileage integer not null default 0 check (current_mileage >= 0),
  registration text,
  km_interval integer not null default 10000 check (km_interval > 0),
  month_interval integer not null default 6 check (month_interval > 0),
  oil_type text,
  created_at timestamptz not null default now()
);

create table if not exists public.maintenance_records (
  id text primary key,
  user_id uuid references auth.users(id) on delete cascade not null,
  vehicle_id text references public.vehicles(id) on delete cascade not null,
  date date not null,
  mileage integer not null check (mileage >= 0),
  oil_brand text,
  oil_type text,
  viscosity text,
  filter_replaced boolean not null default true,
  cost numeric(10,2),
  garage text,
  notes text,
  created_at timestamptz not null default now()
);

alter table public.vehicles enable row level security;
alter table public.maintenance_records enable row level security;
create policy "Users can manage their vehicles" on public.vehicles for all using (auth.uid() = user_id) with check (auth.uid() = user_id);
create policy "Users can manage their records" on public.maintenance_records for all using (auth.uid() = user_id) with check (auth.uid() = user_id);
create index if not exists maintenance_records_vehicle_date_idx on public.maintenance_records(vehicle_id, date desc);
