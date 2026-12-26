import assert from 'node:assert/strict';
import test from 'node:test';
import {databaseAccounts,databaseAccountSetup} from '../product_database_accounts.mjs';

test('application and Flyway get different logins, different fresh passwords and the schema owner role',()=>{
  const first=databaseAccounts(),second=databaseAccounts();
  assert.equal(first.backend.SPRING_DATASOURCE_USERNAME,'sis_app_runtime');
  assert.equal(first.backend.SPRING_FLYWAY_USER,'sis_s404_migrator');
  assert.equal(first.backend.SPRING_FLYWAY_INITSQLS_0,'SET ROLE sis_s404_schema_owner');
  assert.equal(first.setup.SIS_APP_RUNTIME_PASSWORD,first.backend.SPRING_DATASOURCE_PASSWORD);
  assert.equal(first.setup.SIS_MIGRATION_PASSWORD,first.backend.SPRING_FLYWAY_PASSWORD);
  assert.equal(new Set([...Object.values(first.setup),...Object.values(second.setup)]).size,4);
});
test('setup passes only the names of the password variables on the command line',()=>{
  const {args,input}=databaseAccountSetup('owned','sis_new');
  assert.deepEqual(args.slice(0,7),['exec','-i','-e','SIS_APP_RUNTIME_PASSWORD','-e','SIS_MIGRATION_PASSWORD','owned']);
  assert.ok(!args.some(value=>value.includes('=')&&value!=='ON_ERROR_STOP=1'));
  assert.match(input,/Only a new, empty SIS database is allowed/);
});
