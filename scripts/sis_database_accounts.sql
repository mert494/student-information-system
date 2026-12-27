-- S4-04 two-account boundary (#101, Arda 2026-12-26). psql, run by the bootstrap superuser of a NEW cluster that only SIS uses,
-- once per new and empty database and before the first migration. Never run it on an existing or shared cluster: it also closes the
-- maintenance databases "postgres" and "template1" for PUBLIC. It deletes nothing and stops on a database that has any object.
-- Passwords come from the environment of psql. This is not a manifest, a real resource or an E3/E5 enrollment.
\set ON_ERROR_STOP on
\getenv app_password SIS_APP_RUNTIME_PASSWORD
\getenv migration_password SIS_MIGRATION_PASSWORD
\if :{?app_password}
\else
\set app_password ''
\endif
\if :{?migration_password}
\else
\set migration_password ''
\endif
BEGIN;
SELECT set_config('sis.passwords_ready',(:'app_password'<>'' AND :'migration_password'<>'' AND :'app_password'<>:'migration_password')::text,true) AS ready \gset sis_
DO $$ BEGIN
    IF current_setting('sis.passwords_ready')<>'true' THEN
        RAISE EXCEPTION 'SIS_APP_RUNTIME_PASSWORD and SIS_MIGRATION_PASSWORD must be set and different';
    END IF;
    IF current_database() IN ('postgres','template0','template1')
            OR EXISTS (SELECT FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname !~ '^pg_' AND n.nspname<>'information_schema') THEN
        RAISE EXCEPTION 'Only a new, empty SIS database is allowed';
    END IF;
END $$;

-- Group roles without login. V7 grants the runtime privileges to sis_grade_runtime; the owner only owns the schema.
SELECT format('CREATE ROLE %I NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS',name)
FROM unnest(ARRAY['sis_grade_runtime','sis_s404_schema_owner']) name WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname=name) \gexec
SELECT format('CREATE ROLE sis_app_runtime LOGIN INHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD %L',:'app_password')
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname='sis_app_runtime') \gexec
SELECT format('CREATE ROLE sis_s404_migrator LOGIN NOINHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD %L',:'migration_password')
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname='sis_s404_migrator') \gexec
GRANT sis_grade_runtime TO sis_app_runtime WITH INHERIT TRUE, SET TRUE, ADMIN FALSE;
GRANT sis_s404_schema_owner TO sis_s404_migrator WITH INHERIT FALSE, SET TRUE, ADMIN FALSE;

-- Direct database authority of both logins: CONNECT on this database only.
REVOKE ALL ON DATABASE postgres, template1 FROM PUBLIC;
REVOKE ALL ON DATABASE :"DBNAME" FROM PUBLIC;
GRANT CONNECT ON DATABASE :"DBNAME" TO sis_app_runtime, sis_s404_migrator;
GRANT CREATE ON DATABASE :"DBNAME" TO sis_s404_schema_owner;
ALTER SCHEMA public OWNER TO sis_s404_schema_owner;
REVOKE CREATE ON SCHEMA public FROM PUBLIC;

-- A role that existed before with other attributes or memberships must not pass silently.
DO $$ BEGIN
    IF (SELECT array_agg(concat_ws(' ',rolname,rolcanlogin,rolinherit,rolsuper,rolcreatedb,rolcreaterole,rolreplication,rolbypassrls,rolconnlimit,coalesce(rolconfig::text,'-')) ORDER BY rolname::text COLLATE "C")
        FROM pg_roles WHERE rolname IN ('sis_app_runtime','sis_grade_runtime','sis_s404_migrator','sis_s404_schema_owner'))
        IS DISTINCT FROM ARRAY['sis_app_runtime t t f f f f f -1 -','sis_grade_runtime f t f f f f f -1 -','sis_s404_migrator t f f f f f f -1 -','sis_s404_schema_owner f t f f f f f -1 -']
    OR (SELECT array_agg(concat_ws(' ',member::regrole,roleid::regrole,inherit_option,set_option,admin_option) ORDER BY member::regrole::text COLLATE "C",roleid)
        FROM pg_auth_members WHERE member IN ('sis_app_runtime'::regrole,'sis_grade_runtime'::regrole,'sis_s404_migrator'::regrole,'sis_s404_schema_owner'::regrole)
            OR roleid IN ('sis_app_runtime'::regrole,'sis_grade_runtime'::regrole,'sis_s404_migrator'::regrole,'sis_s404_schema_owner'::regrole))
        IS DISTINCT FROM ARRAY['sis_app_runtime sis_grade_runtime t t f','sis_s404_migrator sis_s404_schema_owner f t f'] THEN
        RAISE EXCEPTION 'The SIS roles differ from the approved attributes or memberships';
    END IF;
END $$;
COMMIT;
