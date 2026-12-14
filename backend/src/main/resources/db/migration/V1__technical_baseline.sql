-- Issue #55: technical migration/persistence evidence only; no product model.
-- Once published/applied, keep this file immutable; add a new version instead.
CREATE SCHEMA sis_technical;

CREATE TABLE sis_technical.schema_info (
    id bigint PRIMARY KEY CHECK (id = 1),
    marker varchar(64) NOT NULL,
    created_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO sis_technical.schema_info (id, marker)
VALUES (1, 'issue-55-technical-baseline');
