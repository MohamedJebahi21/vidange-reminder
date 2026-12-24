import { PGlite } from '@electric-sql/pglite';
import { readFile } from 'node:fs/promises';
import assert from 'node:assert/strict';

const db = new PGlite();
// Local PostgreSQL auth harness; no actual Supabase users or credentials.
await db.exec('create role anon; create role authenticated; create schema auth; create table auth.users (id uuid primary key);');
await db.exec(`create function auth.uid() returns uuid language sql stable as
  $$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
  grant usage on schema public, auth to anon, authenticated;
  grant execute on function auth.uid() to anon, authenticated;`);
const migration = (await readFile(new URL('../migrations/202612190001_cloud_sync.sql', import.meta.url), 'utf8'))
  // pgcrypto is unused by this text-ID schema and unavailable in the WASM harness.
  .replace('create extension if not exists "pgcrypto";', '-- pgcrypto omitted only in test harness');
await db.exec(migration);
await db.exec(migration);
const safetyMigration = await readFile(new URL('../migrations/202612240001_production_safety.sql', import.meta.url), 'utf8');
await db.exec(safetyMigration);
await db.exec(safetyMigration);
const a = '11111111-1111-4111-8111-111111111111';
const b = '22222222-2222-4222-8222-222222222222';
await db.exec(`insert into auth.users values ('${a}'), ('${b}');`);
let count = 0;
const check = (name, value) => { assert.ok(value, name); count++; console.log('PASS ' + name); };
const fails = async (name, sql, code) => {
  try { await db.exec(sql); assert.fail(name + ' unexpectedly succeeded'); }
  catch (error) { if (error.code !== code) throw error; count++; console.log('PASS ' + name); }
};
const asUser = async (id) => { await db.exec(`reset role; set role authenticated; select set_config('request.jwt.claim.sub', '${id}', false);`); };
await asUser(a);
await db.exec(`insert into public.vehicles(id,user_id,name,brand,model,year,fuel) values ('va','${a}','Car A','Brand','Model','2025','Petrol');
insert into public.maintenance_records(id,user_id,vehicle_id,date,mileage) values ('ra','${a}','va','2026-01-01',100);
insert into public.app_settings(user_id,settings) values ('${a}','{"language":"fr"}');
insert into public.vehicles(id,user_id,name,brand,model,year,fuel) values ('private-a','${a}','Private A','Brand','Model','2025','Petrol');`);
await asUser(b);
await db.exec(`insert into public.vehicles(id,user_id,name,brand,model,year,fuel) values ('vb','${b}','Car B','Brand','Model','2025','Diesel');`);
check('tenant B cannot read A vehicles', (await db.query("select * from public.vehicles where id='va'")).rows.length === 0);
check('tenant B cannot read A history', (await db.query("select * from public.maintenance_records where id='ra'")).rows.length === 0);
check('tenant B cannot read A settings', (await db.query('select * from public.app_settings')).rows.length === 0);
await fails('cross-tenant history links rejected', `insert into public.maintenance_records(id,user_id,vehicle_id,date,mileage) values ('bad','${b}','private-a','2026-01-01',1)`, '23503');
await db.exec("insert into public.vehicles(id,user_id,name,brand,model,year,fuel) select 'va',auth.uid(),'B imported guest','Brand','Model','2025','Petrol'");
check('same guest ID can be imported by a different tenant', (await db.query("select name from public.vehicles where id='va'")).rows[0].name === 'B imported guest');
check('cross-tenant updates affect no rows', (await db.query("update public.vehicles set name='stolen' where user_id <> auth.uid() returning id")).rows.length === 0);
await fails('cross-tenant inserts rejected', `insert into public.vehicles(id,user_id,name,brand,model,year,fuel) values ('evil','${a}','X','B','M','2025','Petrol')`, '42501');
await fails('settings ownership rejected', `insert into public.app_settings(user_id) values ('${a}')`, '42501');
await asUser(a);
await fails('ownership reassignment rejected', `update public.vehicles set user_id='${b}' where id='va'`, '42501');
await fails('identity reassignment rejected', "update public.vehicles set id='new' where id='va'", '42501');
const first = (await db.query("select revision from public.vehicles where id='va'")).rows[0].revision;
await db.exec("update public.vehicles set current_mileage=200,revision=999 where id='va'");
const second = (await db.query("select revision from public.vehicles where id='va'")).rows[0].revision;
check('server controls monotonic revision', Number(second) === Number(first) + 1);
check('stale compare-and-set rejected', (await db.query(`update public.vehicles set name='lost' where id='va' and revision=${first} returning id`)).rows.length === 0);
await fails('negative costs rejected', "update public.maintenance_records set cost=-1 where id='ra'", '23514');
await db.exec("update public.maintenance_records set cost=1.234 where id='ra'");
check('three decimal currency precision survives round trip', (await db.query("select cost from public.maintenance_records where id='ra'")).rows[0].cost === '1.234');
await fails('excessive mileage rejected', "update public.vehicles set current_mileage=10000001 where id='va'", '23514');
await fails('invalid service interval rejected', "update public.vehicles set km_interval=1 where id='va'", '23514');
await fails('oversized notes rejected', "update public.maintenance_records set notes=repeat('x',4001) where id='ra'", '23514');
await fails('out-of-order mileage rejected', `insert into public.maintenance_records(id,user_id,vehicle_id,date,mileage) values ('older','${a}','va','2025-01-01',200)`, '23514');
await fails('electric conversion with oil history rejected', "update public.vehicles set fuel='Electric' where id='va'", '23514');
await fails('physical deletes denied; tombstones required', "delete from public.vehicles where id='va'", '42501');
await db.exec("update public.vehicles set deleted_at=now() where id='va'");
check('vehicle deletion tombstones history', (await db.query("select deleted_at from public.maintenance_records where id='ra'")).rows[0].deleted_at != null);
await fails('live history cannot target deleted vehicle', `insert into public.maintenance_records(id,user_id,vehicle_id,date,mileage) values ('late','${a}','va','2026-01-01',1)`, '23503');
await db.exec("update public.app_settings set settings='{\"theme\":\"light\"}'");
check('settings revisions increment', Number((await db.query('select revision from public.app_settings')).rows[0].revision) === 2);
await db.exec('reset role; set role anon');
for (const table of ['vehicles', 'maintenance_records', 'app_settings']) {
  await fails('anonymous ' + table + ' denied', 'select * from public.' + table, '42501');
}
await db.exec('reset role');
check('RLS enabled for every synchronized table', (await db.query("select relname from pg_class where relname in ('vehicles','maintenance_records','app_settings') and relrowsecurity")).rows.length === 3);
check('only owner policies remain', (await db.query("select * from pg_policies where schemaname='public'")).rows.length === 3);
await db.exec(`delete from auth.users where id='${b}'`);
check('account deletion cascades only the deleted tenant',
  Number((await db.query(`select count(*) as count from public.vehicles where user_id='${b}'`)).rows[0].count) === 0 &&
  Number((await db.query(`select count(*) as count from public.vehicles where user_id='${a}'`)).rows[0].count) > 0);
const total = Number((await db.query('select count(*) as count from public.vehicles')).rows[0].count);
await db.exec(migration);
await db.exec(safetyMigration);
check('rerunning migration preserves existing rows', Number((await db.query('select count(*) as count from public.vehicles')).rows[0].count) === total);
await db.close();
console.log(count + ' PostgreSQL security checks passed; migration applied twice. This is not a live Supabase test.');
