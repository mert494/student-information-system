import { spawn, spawnSync } from 'node:child_process';
import { createWriteStream, existsSync, mkdirSync, readFileSync, realpathSync, writeFileSync } from 'node:fs';
import { createHash, randomBytes, randomUUID } from 'node:crypto';
import net from 'node:net';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { setTimeout as pause } from 'node:timers/promises';
import { runtimeEnvironment } from './product_runtime_env.mjs';
import { databaseAccounts, databaseAccountSetup } from './product_database_accounts.mjs';
import { alignFixtureSequences, readFixtureSequences, requireConsistentFixtureSequences } from './grade_fixture_sequences.mjs';

// #60/#64. New tmpfs container only. No target URL, account provisioning CLI or existing SIS resource is accepted.
const root = realpathSync.native(fileURLToPath(new URL('../', import.meta.url)));
const image = 'postgres:18.7@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328';
const runId = process.env.SIS_GRADE_E2E_RUN_ID;
const children = [];
let container, directory, manifest;
function check(ok, message) { if (!ok) throw new Error(message); }
function command(program, args, options = {}) {
  const result = spawnSync(program, args, { cwd: root, encoding: 'utf8', windowsHide: true, ...options });
  check(!result.error && result.status === 0, `${program} failed (${result.status}); owned command failed`);
  return result.stdout?.trim() || '';
}
async function port() {
  return new Promise((resolve, reject) => {
    const server = net.createServer(); server.on('error', reject);
    server.listen(0, '127.0.0.1', () => { const value = server.address().port; server.close(() => resolve(value)); });
  });
}
async function ready(probe, child) {
  const end = Date.now() + 90000;
  while (Date.now() < end) {
    check(!child || (child.exitCode === null && !child.spawnFailure), 'Owned server exited');
    if (await probe()) return;
    await pause(150);
  }
  throw new Error('Owned resource startup timed out');
}
function start(program, args, env, label) {
  const child = spawn(program, args, { cwd: label === 'frontend' ? path.join(root, 'frontend') : root, env, windowsHide: true, stdio: ['ignore', 'pipe', 'pipe'] });
  child.on('error', error => { child.spawnFailure = error; });
  const output = createWriteStream(path.join(directory, `${label}.log`), { flags: 'wx' });
  child.stdout.pipe(output); child.stderr.pipe(output); children.push(child); return child;
}
function sql(text) {
  return command('docker', ['exec', '-i', container, 'psql', '-X', '-v', 'ON_ERROR_STOP=1', '-U', 'postgres', '-d', manifest.database, '-At'], { input: text });
}
try {
  check(process.argv.length === 2, 'Extra arguments are forbidden');
  check(process.env.SIS_GRADE_E2E_DISPOSABLE === 'CREATE_NEW_ONLY', 'Explicit disposable fixture authorization required');
  check(runId && /^[a-z0-9][a-z0-9-]{0,39}$/.test(runId), 'Set a fresh lowercase run ID');
  mkdirSync(path.join(root, '_local/product-e2e'), { recursive: true });
  directory = path.join(root, '_local/product-e2e', runId); mkdirSync(directory, { recursive: false });
  const jar = path.join(root, 'backend/target/sis-foundation-0.0.1-SNAPSHOT.jar');
  check(existsSync(jar), 'Build this checkout first');
  const sourceFiles = command('git', ['ls-files', '--cached', '--others', '--exclude-standard', '-z']).split('\0').filter(Boolean).sort();
  const source = sourceFiles.map(file => ({ file, sha256: createHash('sha256').update(readFileSync(path.join(root, file))).digest('hex') }));
  manifest = { schemaVersion: 1, kind: 'product-grade-synthetic-fixture', provisioningAccepted: false, cliActivated: false,
    runId, invocationId: randomUUID(), headSha: command('git', ['rev-parse', 'HEAD']), startedAt: new Date().toISOString(),
    fixtureHelperSha256: createHash('sha256').update(readFileSync(path.join(root, 'backend/target/test-classes/com/example/sis/grade/e2e/GradeFixtureHash.class'))).digest('hex'),
    sourceDigest: createHash('sha256').update(JSON.stringify(source)).digest('hex'), jarSha256: createHash('sha256').update(readFileSync(jar)).digest('hex'),
    database: `sis_grade_e2e_${runId.replaceAll('-', '_')}`, image, status: 'RUNNING' };
  writeFileSync(path.join(directory, 'source.json'), JSON.stringify(source, null, 2));
  const env = { ...runtimeEnvironment(process.env), POSTGRES_PASSWORD: randomBytes(32).toString('base64url'), POSTGRES_DB: manifest.database };
  container = command('docker', ['run', '--detach', '--name', `sis-grade-e2e-${runId}`, '--label', `sis.grade.e2e.run=${runId}`,
    '--tmpfs', '/var/lib/postgresql', '-e', 'POSTGRES_PASSWORD', '-e', 'POSTGRES_DB', '-p', '127.0.0.1::5432', image], { env });
  manifest.containerId = container;
  await ready(() => spawnSync('docker', ['exec', container, 'pg_isready', '-h', '127.0.0.1', '-U', 'postgres', '-d', manifest.database], { stdio: 'ignore', windowsHide: true }).status === 0);
  const address = command('docker', ['port', container, '5432/tcp']); check(/^127\.0\.0\.1:[0-9]+$/.test(address), 'Unexpected mapping');
  check(sql('show server_version;').startsWith('18.7 '), 'PostgreSQL 18.7 required');
  delete env.POSTGRES_PASSWORD; // the bootstrap superuser never reaches the application or the browser
  const accounts = databaseAccounts(), setup = databaseAccountSetup(container, manifest.database);
  command('docker', setup.args, { env: { ...env, ...accounts.setup }, input: setup.input });
  const backendPort = await port(), frontendPort = await port();
  Object.assign(env, { SPRING_PROFILES_ACTIVE: 'postgres', SPRING_DATASOURCE_URL: `jdbc:postgresql://${address}/${manifest.database}`,
    SIS_AUTH_ENABLED: 'true',
    SIS_AUTH_JWT_SECRET_BASE64: randomBytes(48).toString('base64'), SERVER_ADDRESS: '127.0.0.1', SERVER_PORT: String(backendPort),
    VITE_BACKEND_URL: `http://127.0.0.1:${backendPort}`, SIS_GRADE_E2E_BASE_URL: `http://127.0.0.1:${frontendPort}`,
    SIS_PRODUCT_E2E_RUN_DIR: directory, PLAYWRIGHT_JUNIT_SUITE_ID: manifest.invocationId, SIS_GRADE_E2E_DISPOSABLE: 'CREATE_NEW_ONLY', SIS_GRADE_E2E_PASSWORD: randomBytes(24).toString('base64url') });
  const java = process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin/java') : 'java';
  const backend = start(java, ['-jar', jar, '--spring.profiles.active=postgres', '--spring.config.location=classpath:/application.properties,classpath:/application-postgres.properties'],
    { ...env, ...accounts.backend }, 'backend');
  await ready(async () => { try { return (await fetch(env.VITE_BACKEND_URL + '/health', { signal: AbortSignal.timeout(1000) })).ok; } catch { return false; } }, backend);
  check(sql('select (select count(*) from account), (select count(*) from session), (select count(*) from student), (select count(*) from course);') === '0|0|0|0', 'Fresh migration must have no product rows');
  const report = readFileSync(path.join(root, 'backend/target/surefire-reports/TEST-com.example.sis.grade.domain.GradeTest.xml'), 'utf8');
  const cp = /name="java.class.path" value="([^"]+)"/.exec(report)?.[1]?.replaceAll('&amp;', '&').replaceAll('&quot;', '"');
  check(cp, 'Compile test helper and run backend unit tests first');
  const hash = command(java, ['-cp', cp, 'com.example.sis.grade.e2e.GradeFixtureHash'], { env, input: env.SIS_GRADE_E2E_PASSWORD });
  check(/^\$argon2id\$[a-zA-Z0-9$=,+/]+$/.test(hash), 'Invalid fixture hash');
  sql(`begin;
    insert into student(id,student_number,first_name,last_name,email,email_normalized,status) values
      (1,'E2E-001','Synthetic','Student','one@example.test','one@example.test','ACTIVE'),(2,'E2E-002','Other','Student','two@example.test','two@example.test','ACTIVE');
    insert into account(id,username_normalized,password_hash,status,role,student_id) values
      (1,'e2e-instructor','${hash}','ACTIVE','INSTRUCTOR',null),(2,'e2e-other-instructor','${hash}','ACTIVE','INSTRUCTOR',null),
      (3,'e2e-student','${hash}','ACTIVE','STUDENT',1),(4,'e2e-other-student','${hash}','ACTIVE','STUDENT',2),(5,'e2e-admin','${hash}','ACTIVE','ADMIN',null);
    insert into instructor(id,account_id) values(1,1),(2,2);
    insert into department(id,name) values(1,'Synthetic');
    insert into course(id,course_code,course_code_normalized,course_name,local_credit,ects_credit,department_id,status) values(1,'E2E-GRADE','e2e-grade','Synthetic Grade',1,1,1,'ACTIVE');
    insert into academic_term(id) values(1);
    insert into course_offering(id,course_id,term_id,instructor_id,capacity,enrollment_start,enrollment_end,status) values
      (1,1,1,1,10,now()-interval '1 hour',now()+interval '1 day','ACTIVE'),(2,1,1,2,10,now()-interval '1 hour',now()+interval '1 day','ACTIVE');
    insert into enrollment(id,student_id,course_offering_id) values(1,1,1),(2,2,2); commit;`);
  // The newly owned explicit-ID fixture is the only sequence-alignment target.
  manifest.identitySequencePreAlignment = readFixtureSequences(sql);
  try { requireConsistentFixtureSequences(manifest.identitySequencePreAlignment); }
  catch (error) {
    if (error.code !== 'FIXTURE_IDENTITY_BEHIND') throw error;
    manifest.identitySequenceNegativeControlRejected = true;
  }
  check(manifest.identitySequenceNegativeControlRejected === true, 'Expected explicit-ID counter negative control');
  manifest.identitySequenceAligned = alignFixtureSequences(sql);
  function counts() {
    return JSON.parse(sql("select json_build_object('accountCount',(select count(*) from account),'sessionCount',(select count(*) from session),'studentCount',(select count(*) from student),'gradeCount',(select count(*) from grade),'auditCount',(select count(*) from grade_audit));"));
  }
  manifest.preflight = counts();
  writeFileSync(path.join(directory, 'run.json'), JSON.stringify(manifest, null, 2), { flag: 'wx' });
  const frontend = start(process.execPath, [path.join(root, 'frontend/node_modules/vite/bin/vite.js'), '--host', '127.0.0.1', '--port', String(frontendPort), '--strictPort'], env, 'frontend');
  await ready(async () => { try { return (await fetch(env.SIS_GRADE_E2E_BASE_URL)).ok; } catch { return false; } }, frontend);
  command(process.execPath, [path.join(root, 'frontend/node_modules/@playwright/test/cli.js'), 'test', '--config', path.join(root, 'frontend/playwright.grade.config.ts')], { cwd: path.join(root, 'frontend'), env, stdio: 'inherit' });
  manifest.postflight = counts();
  manifest.identitySequencePostflight = requireConsistentFixtureSequences(readFixtureSequences(sql));
  const afterFiles = command('git', ['ls-files', '--cached', '--others', '--exclude-standard', '-z']).split('\0').filter(Boolean).sort();
  const afterSource = afterFiles.map(file => ({ file, sha256: createHash('sha256').update(readFileSync(path.join(root, file))).digest('hex') }));
  check(createHash('sha256').update(JSON.stringify(afterSource)).digest('hex') === manifest.sourceDigest, 'Source changed during execution; rerun the final tree');
  manifest.status = 'EXECUTED';
  writeFileSync(path.join(directory, 'run.json'), JSON.stringify(manifest, null, 2));
  const python = process.env.SIS_E2E_PYTHON || (process.platform === 'win32' ? 'python' : 'python3');
  command(python, [path.join(root, 'scripts/verify_playwright_evidence.py'), '--suite', 'grade', '--directory', directory,
    '--run-id', runId, '--invocation-id', manifest.invocationId, '--expected-head', manifest.headSha], { stdio: 'inherit' });
  manifest.status = 'PASS';
} catch (error) { console.error(error.message); if (manifest) { manifest.status = 'FAIL'; manifest.error = error.message; } process.exitCode = 1; }
finally {
  for (const child of children) if (child.exitCode === null) { child.kill(); await new Promise(resolve => { child.once('exit', resolve); setTimeout(resolve, 5000); }); }
  if (container) { try { command('docker', ['rm', '-f', container]); } catch { process.exitCode = 1; if (manifest) manifest.cleanupFailed = true; } }
  if (manifest) { manifest.finishedAt = new Date().toISOString(); writeFileSync(path.join(directory, 'run.json'), JSON.stringify(manifest, null, 2)); }
}
if (!process.exitCode) console.log(`Grade product E2E PASS: ${runId}; synthetic fixture, not provisioning acceptance`);
