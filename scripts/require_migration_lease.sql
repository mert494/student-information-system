-- S4-04 E6 candidate: refuse DDL from sessions that do not hold the exclusive migration lease on (0x534953,1).
-- Run once by a superuser on the isolated S4-04 database, after the first migration (Flyway refuses a non-empty schema).
-- It adds one function to public, so the v2 security fingerprint must cover the event trigger, the function and their owner. Event triggers need a superuser, so this is not a Flyway migration.
-- Limits: a superuser can switch it off, and DML is not covered; roles and network access must exclude those sessions.
create function public.require_migration_lease() returns event_trigger
language plpgsql set search_path = pg_catalog as $$
begin
    if not exists (
        select 1 from pg_locks
        where locktype = 'advisory' and mode = 'ExclusiveLock' and pid = pg_backend_pid() and granted
          and database = (select oid from pg_database where datname = current_database())
          and classid = 5458259 and objid = 1 and objsubid = 2
    ) then
        raise exception 'DDL requires the SIS migration lease' using errcode = '42501';
    end if;
end;
$$;
revoke all on function public.require_migration_lease() from public;
create event trigger sis_require_migration_lease on ddl_command_start
    execute function public.require_migration_lease();
