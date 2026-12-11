-- #52 AD-AUTH-04/05. No automatic privilege assignment or bootstrap.
-- Existing V5 accounts require an operator-reviewed, explicit role mapping.
-- If needed, an authorized operator may pre-stage a nullable account.role column
-- and approved per-account values BEFORE running V6. Never use a blanket default.
ALTER TABLE public.account ADD COLUMN IF NOT EXISTS role VARCHAR(16);
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM public.account WHERE role IS NULL OR role NOT IN ('ADMIN','INSTRUCTOR','STUDENT')) THEN
        RAISE EXCEPTION 'V6 requires an explicitly reviewed ADMIN/INSTRUCTOR/STUDENT role for every existing Account; no roles were assigned'
            USING ERRCODE = '23514';
    END IF;
END $$;
ALTER TABLE public.account ALTER COLUMN role DROP DEFAULT;
ALTER TABLE public.account ALTER COLUMN role TYPE VARCHAR(16) USING role::VARCHAR(16);
ALTER TABLE public.account ALTER COLUMN role SET NOT NULL;
ALTER TABLE public.account ADD CONSTRAINT ck_account_role CHECK (role IN ('ADMIN','INSTRUCTOR','STUDENT'));
ALTER TABLE public.instructor ADD COLUMN account_id BIGINT NULL;
ALTER TABLE public.instructor ADD CONSTRAINT uq_instructor_account UNIQUE (account_id);
ALTER TABLE public.instructor ADD CONSTRAINT fk_instructor_account FOREIGN KEY (account_id) REFERENCES public.account(id);
