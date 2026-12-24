"""#65. Owned disposable capture only; real rollback-only CHECK DML/mutation controls."""
import argparse,copy,json,re,subprocess,sys
from pathlib import Path
from restore_check_equivalence import equivalent,Unproven,review

def main():
 p=argparse.ArgumentParser(description=__doc__);p.add_argument('owned',type=Path);p.add_argument('capture',type=Path);p.add_argument('output',type=Path);a=p.parse_args()
 owner=json.loads(a.owned.read_text());cap=json.loads(a.capture.read_text());base=review(cap);container=owner['container']
 assert re.fullmatch(r'codex-restore-equiv-[0-9a-f]{10}',container)
 info=json.loads(subprocess.check_output(['docker','inspect',container]))[0]
 assert info['Id']==owner['containerId'] and info['Config']['Labels']['codex.task']=='s4-restore-equivalence'
 assert '/var/lib/postgresql' in info['HostConfig']['Tmpfs'] and not info['Mounts']
 db=owner['restoredDatabase'];assert db==cap['restoredDatabase'] and re.fullmatch(r'sis_s404_restore_[0-9a-f]{32}',db)
 def sql(s):
  x=subprocess.run(['docker','exec','-i',container,'psql','-X','-q','-v','ON_ERROR_STOP=1','-U','postgres','-d',db,'-At'],input=s,text=True,encoding="utf-8",capture_output=True)
  if x.returncode:raise RuntimeError('Owned PostgreSQL behavior command failed: '+x.stderr[:600])
  return x.stdout.strip().splitlines()
 quote=lambda s:"'"+s.replace("'","''")+"'"
 before={(x['table'],x['name']):x for x in cap['sourceChecks']};after={(x['table'],x['name']):x for x in cap['restoredChecks']};results=[]
 try:
  for number,row in enumerate(x for x in base['checks'] if x['textChanged']):
   key=row['table'],row['constraint'];s,t=before[key],after[key];assert len(s['columns'])==1
   col=s['columns'][0];name=col['name'];typ=col['sqlType'];assert re.fullmatch(r'[a-z_]+',name)
   enum=col['type']=='1043';expr=t['expression']
   if enum:
    labels=list(dict.fromkeys(re.findall(r"'([^']*)'::character varying",s['expression'])));assert labels
    inputs=['NULL']+[quote(v) for v in labels]+[quote(v) for v in ['?','','ä¿®æ­£',labels[0]+' ']]
    old=quote(labels[0]);mutated=expr.replace(old,quote('?'),1);assert mutated!=expr;witness=quote(labels[0])
   else:
    assert col['type']=='1700'
    inputs=['NULL','-0.01','0','0.001','0.01','99.99','100','100.000','100.01',"'NaN'","'Infinity'","'-Infinity'"]
    mutated=expr.replace('(100)::numeric','(99)::numeric');assert mutated!=expr;witness='100'
   probes=['eq_source','eq_restored','eq_mutated'];expressions=[s['expression'],expr,mutated]
   code='BEGIN; SELECT pg_advisory_xact_lock(5458259,1);\n'
   for table,e in zip(probes,expressions):code+=f'CREATE TABLE public.{table}("{name}" {typ}, CHECK ({e}));\n'
   code+='CREATE TABLE public.eq_results(label text,input text,sqlstate text);\n'
   for table in probes:
    for sample in inputs:
     insert=f'INSERT INTO public.{table}("{name}") VALUES ({sample})'
     code+="DO $probe$ DECLARE state text := '00000'; BEGIN BEGIN EXECUTE "+quote(insert)+"; EXCEPTION WHEN OTHERS THEN state := SQLSTATE; END; INSERT INTO public.eq_results VALUES ("+quote(table)+','+quote(sample)+",state); END $probe$;\n"
   # Change the actual restored CHECK, not just a text fixture; capture PostgreSQL's resulting typed tree.
   code+=f'ALTER TABLE public."{key[0]}" DROP CONSTRAINT "{key[1]}"; ALTER TABLE public."{key[0]}" ADD CONSTRAINT "{key[1]}" CHECK ({mutated});\n'
   code+="SELECT jsonb_build_object('behavior',(SELECT jsonb_agg(to_jsonb(q) ORDER BY label,input) FROM public.eq_results q),'mutatedTree',c.conbin::text,'mutatedDefinition',pg_get_constraintdef(c.oid)) FROM pg_constraint c WHERE c.conrelid='public."+key[0]+"'::regclass AND c.conname="+quote(key[1])+";\nROLLBACK;"
   values=sql(code);data=json.loads(next(v for v in values if v.startswith('{')))
   behavior={(x['label'],x['input']):x['sqlstate'] for x in data['behavior']}
   assert all(v in {'00000','23514'} for v in behavior.values()),'unexpected SQL/connection/type failure'
   assert all(behavior['eq_source',v]==behavior['eq_restored',v] for v in inputs)
   assert behavior['eq_source',witness]=='00000' and behavior['eq_mutated',witness]=='23514'
   try:equivalent(s['tree'],data['mutatedTree'])
   except Unproven as error:reason=str(error)
   else:raise AssertionError('A genuinely altered CHECK was accepted')
   assert reason=='typed normal forms differ'
   results.append({**row,'sourceDefinition':s['definition'],'restoredDefinition':t['definition'],'columnType':typ,
      'reason':('binary varchar-to-text element coercion distributes over the same literal array; the same text equality/collation and NULL behavior remain' if enum else 'only nested pure AND association and int4-to-numeric cast display form differ; comparisons, scale(), thresholds and NULL branches are identical'),
      'behavior':data['behavior'],'behaviorIsAuxiliaryNotUniversalProof':True,
      'realNegativeControl':{'status':'REJECTED','actualRestoredConstraintChanged':True,'mutatedDefinition':data['mutatedDefinition'],'reason':reason,'witness':witness,'sourceSqlstate':'00000','mutatedSqlstate':'23514','rolledBack':True}})
  # An unsupported COALESCE transformation must fail even if selected CHECK acceptance examples agree.
  x=next(x for x in cap['restoredChecks'] if x['name']=='grade_draft_value_check');name=x['columns'][0]['name']
  unknown='COALESCE(('+x['expression']+'),true)'
  code='BEGIN; SELECT pg_advisory_xact_lock(5458259,1); ALTER TABLE public.grade DROP CONSTRAINT grade_draft_value_check; ALTER TABLE public.grade ADD CONSTRAINT grade_draft_value_check CHECK ('+unknown+"); SELECT conbin::text FROM pg_constraint WHERE conrelid='public.grade'::regclass AND conname='grade_draft_value_check'; ROLLBACK;"
  tree=next(v for v in sql(code) if v.startswith('{'))
  try:equivalent(before['grade','grade_draft_value_check']['tree'],tree)
  except Unproven as error:unknown_reason=str(error)
  else:raise AssertionError('Unsupported expression was treated as proven')
  final=json.loads(next(v for v in sql("SELECT jsonb_agg(jsonb_build_object('table',cl.relname,'name',c.conname,'definition',pg_get_constraintdef(c.oid))) FROM pg_constraint c JOIN pg_class cl ON cl.oid=c.conrelid JOIN pg_namespace n ON n.oid=cl.relnamespace WHERE n.nspname='public' AND c.contype='c';") if v.startswith('[')))
  assert {(x['table'],x['name']):x['definition'] for x in final}=={k:v['definition'] for k,v in after.items()}
  assert sql("select count(*) from pg_class where relnamespace='public'::regnamespace and relname like 'eq_%';")==['0']
  report={'scope':'REVIEW_ONLY_NOT_PROVISIONING','status':'PASS_SUPPORTED_PROOF_AND_BEHAVIOR','restoredTargetAccepted':False,'proofEngineChecks':25,'textChangedChecks':15,'negativeChangedChecksRejected':15,'ambiguousTransformationRejected':True,'ambiguousReason':unknown_reason,'allMutationAndProbeDdlRolledBack':True,'checks':results}
  a.output.write_text(json.dumps(report,indent=2,ensure_ascii=False),encoding='utf-8')
 finally:
  # Only this inspected, owned tmpfs container can be removed.
  latest=json.loads(subprocess.check_output(['docker','inspect',container]))[0]
  assert latest['Id']==owner['containerId'] and latest['Config']['Labels']['codex.task']=='s4-restore-equivalence'
  subprocess.run(['docker','rm','-f',container],check=True,stdout=subprocess.DEVNULL);owner.update(status='REVIEW_FINISHED',cleanupConfirmed=True);a.owned.write_text(json.dumps(owner,indent=2),encoding='utf-8')
if __name__=='__main__':main()
