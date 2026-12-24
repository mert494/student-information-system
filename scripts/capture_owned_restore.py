"""#65. New tmpfs PG18.7 only; capture, prove, run negative DML controls, remove owned server."""
import argparse,hashlib,json,os,re,shutil,subprocess,sys,time,uuid,xml.etree.ElementTree as ET
from pathlib import Path
from restore_check_equivalence import ROOT,review
IMAGE='postgres:18.7@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328'
def main():
 p=argparse.ArgumentParser(description=__doc__);p.add_argument('output',type=Path);p.add_argument('--classpath-report',type=Path,required=True);a=p.parse_args();a.output.mkdir(parents=True,exist_ok=False)
 target=ROOT/'backend/target/restore-equivalence-capture.json';assert not target.exists(),'capture output already exists'
 java=Path(os.environ['JAVA_HOME'])/'bin/java.exe';assert java.exists()
 x=ET.parse(a.classpath_report).getroot();cp=next(p.attrib['value'] for p in x.find('properties') if p.attrib['name']=='java.class.path');deps=[v for v in cp.split(os.pathsep) if v.endswith('.jar')];cp=os.pathsep.join([str(ROOT/'backend/target/test-classes'),str(ROOT/'backend/target/classes')]+deps)
 env={k:v for k,v in os.environ.items() if not k.startswith(('SIS_','SPRING_')) and k not in {'JAVA_TOOL_OPTIONS','_JAVA_OPTIONS','JDK_JAVA_OPTIONS'}};env['POSTGRES_PASSWORD']='isolated-test-only'
 name='codex-restore-equiv-'+uuid.uuid4().hex[:10];cid=subprocess.check_output(['docker','run','-d','--name',name,'--label','codex.task=s4-restore-equivalence','--tmpfs','/var/lib/postgresql','-e','POSTGRES_PASSWORD','-p','127.0.0.1::5432',IMAGE],env=env).decode().strip();assert re.fullmatch('[a-f0-9]{64}',cid)
 record={'container':name,'containerId':cid,'label':'s4-restore-equivalence','image':IMAGE,'status':'CAPTURING','freshRunId':str(uuid.uuid4())};owned=a.output/'owned.json';owned.write_text(json.dumps(record),encoding='utf-8')
 try:
  ready=False
  for _ in range(150):
   if subprocess.run(['docker','exec',name,'pg_isready','-U','postgres','-h','127.0.0.1'],capture_output=True).returncode==0:ready=True;break
   time.sleep(.2)
  assert ready,'new owned PostgreSQL not ready'
  address=subprocess.check_output(['docker','port',name,'5432/tcp']).decode().strip();assert re.fullmatch(r'127\.0\.0\.1:\d+',address)
  env.update(SIS_DEMO_TEST_DISPOSABLE='yes',SIS_DEMO_TEST_CONTAINER=name,SIS_DEMO_TEST_SERVER='jdbc:postgresql://'+address,SIS_DEMO_TEST_USER='postgres',SIS_DEMO_TEST_PASSWORD='isolated-test-only')
  with (a.output/'capture.log').open('wb') as log:subprocess.run([str(java),'-ea','-cp',cp,'com.example.sis.operator.RestoreEquivalenceCapture'],cwd=ROOT/'backend',env=env,stdout=log,stderr=subprocess.STDOUT,check=True)
  cap=json.loads(target.read_text());record.update(sourceDatabase=cap['sourceDatabase'],restoredDatabase=cap['restoredDatabase'],status='REVIEW_PENDING');owned.write_text(json.dumps(record),encoding='utf-8');shutil.copyfile(target,a.output/'capture.json')
  (a.output/'proof.json').write_text(json.dumps(review(cap),indent=2),encoding='utf-8')
  subprocess.run([sys.executable,str(ROOT/'scripts/run_restore_check_behavior.py'),str(owned),str(a.output/'capture.json'),str(a.output/'behavior.json')],check=True)
 finally:
  current=subprocess.run(['docker','inspect',name],capture_output=True)
  if current.returncode==0:
   obj=json.loads(current.stdout)[0];assert obj['Id']==cid and obj['Config']['Labels']['codex.task']=='s4-restore-equivalence';subprocess.run(['docker','rm','-f',name],check=True,stdout=subprocess.DEVNULL)
   record.update(cleanupConfirmed=True,status='STOPPED_AFTER_RUN');owned.write_text(json.dumps(record),encoding='utf-8')
if __name__=='__main__':main()
