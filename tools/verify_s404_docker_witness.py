"""Owned disposable Docker/PG resource-witness experiment, never target enrollment.

Creates only unique labelled resources, including a copy of its own empty PGDATA.
No host PostgreSQL port; no existing SIS container/volume/database is used.
"""
import argparse,datetime,json,os,secrets,subprocess,sys,time,uuid
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'scripts'))
from s404_resource_witness import inspect,observe,postgres_tuple,DIGEST

IMAGE='postgres:18.7@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328'
def command(*args,env=None):return subprocess.check_output(['docker',*args],text=True,env=env).strip()
def ready(container):
 deadline=time.monotonic()+90
 while time.monotonic()<deadline:
  state=inspect('container',container)['State']
  if state.get('Health',{}).get('Status')=='healthy':return
  if not state['Running']:raise RuntimeError('Owned PostgreSQL exited')
  time.sleep(.2)
 raise RuntimeError('Owned PostgreSQL readiness timeout')
def main():
 p=argparse.ArgumentParser(description=__doc__);p.add_argument('--confirm-disposable',choices=['CREATE_NEW_ONLY'],required=True);p.add_argument('--out',type=Path,required=True);a=p.parse_args()
 a.out.mkdir(exist_ok=False,parents=True)
 project='s404-witness-test-'+uuid.uuid4().hex[:12];containers=[]
 network=command('network','create','--internal','--label','com.docker.compose.project='+project,project)
 source_volume=project+'-source';copy_volume=project+'-copy'
 for name in [source_volume,copy_volume]:command('volume','create','--label','com.docker.compose.project='+project,name)
 results=[]
 env=os.environ.copy();env['POSTGRES_PASSWORD']=secrets.token_urlsafe(32)
 def start(suffix,volume):
  c=command('run','--detach','--name',project+'-'+suffix,'--label','com.docker.compose.project='+project,'--label','com.docker.compose.service=postgres','--network',project,'--network-alias','postgres','--mount','type=volume,source='+volume+',target=/var/lib/postgresql','-e','POSTGRES_PASSWORD','-e','POSTGRES_DB=sis_candidate','--health-cmd','pg_isready -h 127.0.0.1 -U postgres -d sis_candidate','--health-interval','1s','--health-retries','60',IMAGE,env=env)
  containers.append(c);ready(c);return c
 try:
  source=start('source',source_volume);c=inspect('container',source);v=inspect('volume',source_volume)
  db=postgres_tuple(source,'sis_candidate','postgres')
  expected={'jdbcTarget':'jdbc:postgresql://postgres:5432/sis_candidate',**db,'project':project,'containerId':source,'volumeName':source_volume,'volumeCreatedAt':v['CreatedAt'],'networkId':network,'imageId':c['Image'],'imageDigest':DIGEST}
  read_db=lambda container,database:postgres_tuple(container,database,'postgres')
  witness=observe(expected,'d'*32,source,read_database=read_db);results.append('exact_resource_and_db_observation')
  for field,value in [('project','wrong-project'),('systemIdentifier','0'),('imageId','sha256:'+'0'*64)]:
   bad={**expected,field:value}
   try:observe(bad,'d'*32,source,read_database=read_db)
   except ValueError:results.append('denied_'+field)
   else:raise AssertionError('Wrong identity accepted: '+field)
  command('stop',source)
  command('run','--rm','--network','none','--read-only','--mount','type=volume,source='+source_volume+',target=/from,readonly','--mount','type=volume,source='+copy_volume+',target=/to','--entrypoint','/bin/sh',IMAGE,'-c','cp -a /from/. /to/')
  copied=start('copy',copy_volume);copied_db=postgres_tuple(copied,'sis_candidate','postgres')
  if db!=copied_db:raise AssertionError('The owned copied volume must preserve the entire PostgreSQL identity tuple')
  results.append('copied_volume_pg_tuple_identical')
  # Even allowing a new worker container cannot enroll a different data volume.
  contextual={**expected,'containerId':copied}
  try:observe(contextual,'d'*32,copied,read_database=read_db)
  except ValueError as error:
   if 'volume' not in str(error).lower():raise AssertionError('Copy must be denied by volume binding') from error
   results.append('copied_volume_denied_by_independent_mount_binding')
  else:raise AssertionError('Copied volume accepted')
  (a.out/'result.json').write_text(json.dumps({'scope':'OWNED_DISPOSABLE_TEST_ONLY_NOT_TARGET_ACCEPTANCE','status':'PASS','cases':results,'sourceSystemIdentifier':db['systemIdentifier'],'copiedSystemIdentifier':copied_db['systemIdentifier'],'noPublishedPostgresPort':True,'unsignedWitnessRequiresExternalSignature':True},indent=2)+'\n')
  print('Real Docker/PostgreSQL witness experiment PASS:',len(results),'checks; copied volume denied')
 finally:
  for c in containers:subprocess.run(['docker','stop',c],capture_output=True)
  # Own volumes/networks retained; no deletion/prune or existing-resource operation.
if __name__=='__main__':main()
