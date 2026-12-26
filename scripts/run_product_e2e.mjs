import {spawn,spawnSync} from 'node:child_process';
import {createWriteStream,existsSync,mkdirSync,readFileSync,writeFileSync} from 'node:fs';
import {createHash,randomBytes,randomUUID} from 'node:crypto';
import net from 'node:net';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {setTimeout as pause} from 'node:timers/promises';
import {runtimeEnvironment} from './product_runtime_env.mjs';
import {databaseAccounts,databaseAccountSetup} from './product_database_accounts.mjs';

const root=fileURLToPath(new URL('../',import.meta.url));
const runId=process.env.SIS_PRODUCT_E2E_RUN_ID;
const image='postgres:18.7@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328';
function require(value,message){if(!value)throw new Error(message);}
function command(program,args,options={}) {
  const result=spawnSync(program,args,{cwd:root,encoding:'utf8',...options});
  if(result.error||result.status!==0) {
    let detail=result.stderr||result.error?.message||'No child diagnostic';
    for(const key of ['POSTGRES_PASSWORD','SIS_APP_RUNTIME_PASSWORD','SIS_MIGRATION_PASSWORD','SIS_AUTH_JWT_SECRET_BASE64']) {
      const secret=options.env?.[key];if(secret)detail=detail.replaceAll(secret,'[REDACTED]');
    }
    if(directory)writeFileSync(path.join(directory,'command-error.log'),`${program} status ${result.status}: ${detail}\n`,{flag:'a'});
    throw new Error(`${program} failed (status ${result.status}); inspect owned run diagnostics`);
  }
  return result.stdout?.trim()||'';
}
async function port(){return await new Promise((resolve,reject)=>{const server=net.createServer();server.on('error',reject);server.listen(0,'127.0.0.1',()=>{const value=server.address().port;server.close(()=>resolve(value));});});}
async function ready(check,child) {
  const limit=Date.now()+60000;
  while(Date.now()<limit) {
    require(!child||(child.exitCode===null&&!child.spawnFailure),'Owned server exited before readiness');
    if(await check())return;
    await pause(100); // bounded infrastructure readiness polling, never a UI/test delay or retry
  }
  throw new Error('Owned test resource readiness timed out');
}
const children=[];
let container,manifest,directory;
function start(program,args,env,label) {
  const output=createWriteStream(path.join(directory,label+'.log'),{flags:'wx'});
  const child=spawn(program,args,{cwd:label==='frontend'?path.join(root,'frontend'):root,env,stdio:['ignore','pipe','pipe'],windowsHide:true});
  child.on('error',error=>{child.spawnFailure=error;});
  child.stdout.pipe(output);child.stderr.pipe(output);children.push(child);return child;
}
try {
  require(process.argv.length===2,'Extra test/discovery/retry arguments are forbidden');
  require(process.env.SIS_PRODUCT_E2E_DISPOSABLE==='CREATE_NEW_ONLY','Explicit disposable test resource authorization required');
  require(runId&&/^[a-z0-9][a-z0-9-]{0,39}$/.test(runId),'Set a fresh lowercase SIS_PRODUCT_E2E_RUN_ID');
  require(command('git',['status','--porcelain'])==='','Commit the reviewed source before producing exact-HEAD evidence');
  const jar=path.join(root,'backend/target/sis-foundation-0.0.1-SNAPSHOT.jar');
  require(existsSync(jar),'Build this checkout backend with clean verify first');
  mkdirSync(path.join(root,'_local/product-e2e'),{recursive:true});
  directory=path.join(root,'_local/product-e2e',runId);mkdirSync(directory); // existing ID refuses before DB access
  manifest={schemaVersion:1,kind:'product-anonymous',runId,invocationId:randomUUID(),headSha:command('git',['rev-parse','HEAD']),
    startedAt:new Date().toISOString(),jarSha256:createHash('sha256').update(readFileSync(jar)).digest('hex')};
  const env={...runtimeEnvironment(process.env),POSTGRES_PASSWORD:randomBytes(32).toString('base64url'),POSTGRES_DB:'sis_e2e_'+runId.replaceAll('-','_')};
  container=command('docker',['run','--detach','--name','sis-e2e-'+runId,'--label','sis.e2e.run='+runId,'--tmpfs','/var/lib/postgresql',
    '-e','POSTGRES_PASSWORD','-e','POSTGRES_DB','-p','127.0.0.1::5432',image],{env});
  // TCP excludes the entrypoint's temporary Unix-only initialization server.
  await ready(async()=>spawnSync('docker',['exec',container,'pg_isready','-h','127.0.0.1','-U','postgres','-d',env.POSTGRES_DB],{stdio:'ignore',windowsHide:true}).status===0);
  manifest.containerId=container;manifest.postgresImage=image;
  manifest.postgresVersion=command('docker',['exec',container,'psql','-U','postgres','-d',env.POSTGRES_DB,'-At','-c','show server_version;']);
  require(manifest.postgresVersion.split(' ')[0]==='18.7','Unexpected PostgreSQL test version');
  const address=command('docker',['port',container,'5432/tcp']);require(/^127\.0\.0\.1:[0-9]+$/.test(address),'Unexpected container port mapping');
  delete env.POSTGRES_PASSWORD; // the bootstrap superuser never reaches the application or the browser
  const accounts=databaseAccounts(),setup=databaseAccountSetup(container,env.POSTGRES_DB);
  command('docker',setup.args,{env:{...env,...accounts.setup},input:setup.input});
  const backendPort=await port(),frontendPort=await port();
  Object.assign(env,{SPRING_PROFILES_ACTIVE:'postgres',SPRING_DATASOURCE_URL:`jdbc:postgresql://${address}/${env.POSTGRES_DB}`,
    SIS_AUTH_ENABLED:'true',
    SIS_AUTH_JWT_SECRET_BASE64:randomBytes(48).toString('base64'),SERVER_ADDRESS:'127.0.0.1',SERVER_PORT:String(backendPort),
    VITE_BACKEND_URL:`http://127.0.0.1:${backendPort}`,SIS_PRODUCT_E2E_BASE_URL:`http://127.0.0.1:${frontendPort}`,
    SIS_PRODUCT_E2E_RUN_DIR:directory,PLAYWRIGHT_JUNIT_SUITE_ID:manifest.invocationId});
  manifest.frontendURL=env.SIS_PRODUCT_E2E_BASE_URL;manifest.backendURL=env.VITE_BACKEND_URL;
  const java=process.env.JAVA_HOME?path.join(process.env.JAVA_HOME,'bin',process.platform==='win32'?'java.exe':'java'):'java';
  const backend=start(java,['-jar',jar,'--spring.profiles.active=postgres',
    '--spring.config.location=classpath:/application.properties,classpath:/application-postgres.properties',
    '--spring.datasource.url='+env.SPRING_DATASOURCE_URL],{...env,...accounts.backend},'backend');
  await ready(async()=>{try{return (await fetch(env.VITE_BACKEND_URL+'/health',{signal:AbortSignal.timeout(1000)})).ok;}catch{return false;}},backend);
  function counts(){const value=command('docker',['exec',container,'psql','-U','postgres','-d',env.POSTGRES_DB,'-At','-c',
    'select (select count(*) from public.account),(select count(*) from public.session);']);require(value==='0|0','Anonymous fixture must have zero Account/Session rows');return {accountCount:0,sessionCount:0};}
  manifest.preflight=counts();writeFileSync(path.join(directory,'run.json'),JSON.stringify(manifest,null,2),{flag:'wx'});
  const frontend=start(process.execPath,[path.join(root,'frontend/node_modules/vite/bin/vite.js'),'--host','127.0.0.1','--port',String(frontendPort),'--strictPort'],env,'frontend');
  await ready(async()=>{try{return (await fetch(env.SIS_PRODUCT_E2E_BASE_URL,{signal:AbortSignal.timeout(1000)})).ok;}catch{return false;}},frontend);
  command(process.execPath,[path.join(root,'frontend/node_modules/@playwright/test/cli.js'),'test','--config',path.join(root,'frontend/playwright.product.config.ts')],{cwd:path.join(root,'frontend'),env,stdio:'inherit'});
  manifest.postflight=counts();writeFileSync(path.join(directory,'run.json'),JSON.stringify(manifest,null,2));
} catch(error) {console.error(error.message);process.exitCode=1;}
finally {
  for(const child of children) {if(child.exitCode===null)child.kill();}
  if(container) {try {command('docker',['stop',container]);}catch {console.error('Owned test container cleanup failed');process.exitCode=1;}}
}
if(!process.exitCode) {
  try {
    const python=process.env.SIS_E2E_PYTHON||(process.platform==='win32'?'python':'python3');
    command(python,[path.join(root,'scripts/verify_playwright_evidence.py'),'--directory',directory,'--run-id',runId,
      '--invocation-id',manifest.invocationId,'--expected-head',manifest.headSha],{stdio:'inherit'});
    console.log('Product E2E PASS:',runId);
  }catch(error){console.error(error.message);process.exitCode=1;}
}
