-- #65 review-only authority template, mirrored by DemoAdminV7Fixture.
-- NOT a migration/startup script. No runtime path installs this role or enrolls
-- deployment credentials/identity. Apply only after independent target approval.
-- The schema owner must already own the immutable V1-V7 schema. The provisioning
-- login below is the explicit source-template role, not an enrolled real identity.
CREATE ROLE sis_s404_coordinator NOLOGIN NOSUPERUSER NOCREATEDB
    NOCREATEROLE NOREPLICATION NOBYPASSRLS;
GRANT USAGE ON SCHEMA public TO sis_s404_coordinator;
GRANT SELECT, MAINTAIN ON TABLE
    public.academic_term, public.account, public.course, public.course_offering,
    public.department, public.enrollment, public.flyway_schema_history,
    public.grade, public.grade_audit, public.instructor, public.session, public.student
TO sis_s404_coordinator;
GRANT INSERT ON public.account TO sis_s404_coordinator;
GRANT USAGE ON SEQUENCE public.account_id_seq TO sis_s404_coordinator;
GRANT sis_s404_coordinator TO sis_s404_login WITH INHERIT FALSE, SET TRUE, ADMIN FALSE;
-- No INSERT outside Account, UPDATE/DELETE/TRUNCATE/REFERENCES/TRIGGER, ownership,
-- CREATE/TEMP, or admin membership. Runtime audit privileges are unchanged.
