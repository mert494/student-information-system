import { randomBytes } from 'node:crypto';
import { readFileSync } from 'node:fs';

// #101, S4-04: owned test servers use the same two logins and the same setup SQL as CI and Compose.
const setup = new URL('./sis_database_accounts.sql', import.meta.url);

/** Fresh random passwords; `setup` goes only to psql and `backend` only to the application process. */
export function databaseAccounts() {
  const application = randomBytes(32).toString('base64url'), migration = randomBytes(32).toString('base64url');
  return {
    setup: { SIS_APP_RUNTIME_PASSWORD: application, SIS_MIGRATION_PASSWORD: migration },
    backend: {
      SPRING_DATASOURCE_USERNAME: 'sis_app_runtime', SPRING_DATASOURCE_PASSWORD: application,
      SPRING_FLYWAY_USER: 'sis_s404_migrator', SPRING_FLYWAY_PASSWORD: migration,
      SPRING_FLYWAY_INITSQLS_0: 'SET ROLE sis_s404_schema_owner',
    },
  };
}

/** docker exec arguments and stdin for the new, still empty database of an owned container. No value reaches the command line. */
export function databaseAccountSetup(container, database) {
  return {
    args: ['exec', '-i', '-e', 'SIS_APP_RUNTIME_PASSWORD', '-e', 'SIS_MIGRATION_PASSWORD', container,
      'psql', '-X', '-q', '-v', 'ON_ERROR_STOP=1', '-U', 'postgres', '-d', database, '-f', '-'],
    input: readFileSync(setup, 'utf8'),
  };
}
