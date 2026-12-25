"""#65. Review-only PostgreSQL18.7 typed CHECK equivalence. Never a provisioning validator.

The fixed source manifest is authoritative. Only source-position/display annotations,
pure three-valued AND association, and binary varchar[]->text[] elementwise coercion
are normalized. Unknown syntax/types/functions/fields and unequal normal forms FAIL.
See docs/sprint4/RESTORE_CHECK_EQUIVALENCE.md for the proof obligations and boundaries.
"""
import argparse, copy, hashlib, json, re
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
# #65 / F110-1: independently verified against immutable #101 815928867bb6cd2d6785f48f4fe1a7d440fee207.
# Arda's reviewed anchor: #110 issuecomment-8047422275. Never supplied by target, environment or CLI.
TRUSTED_MANIFEST_SHA256='239b176df3be595babc02042f6df137515c524c6ae08b309b61843a2af9b8e5b'
FIELDS={
 'VAR':'varno varattno vartype vartypmod varcollid varnullingrels varlevelsup varreturningtype varnosyn varattnosyn location',
 'CONST':'consttype consttypmod constcollid constlen constbyval constisnull location constvalue',
 'RELABELTYPE':'arg resulttype resulttypmod resultcollid relabelformat location',
 'ARRAYEXPR':'array_typeid array_collid element_typeid elements multidims list_start list_end location',
 'ARRAYCOERCEEXPR':'arg elemexpr resulttype resulttypmod resultcollid coerceformat location',
 'CASETESTEXPR':'typeId typeMod collation',
 'SCALARARRAYOPEXPR':'opno opfuncid hashfuncid negfuncid useOr inputcollid args location',
 'BOOLEXPR':'boolop args location',
 'OPEXPR':'opno opfuncid opresulttype opretset opcollid inputcollid args location',
 'FUNCEXPR':'funcid funcresulttype funcretset funcvariadic funcformat funccollid inputcollid args location',
 'NULLTEST':'arg nulltesttype argisrow location'}
FIELDS={k:set(v.split()) for k,v in FIELDS.items()}
OPS={'98','1324','1325','1752','1753','1754','1755','1756','1757','521','523','525'}
FUNCS={'1317','1740','3281','885'}
OPFUNCS={'67','147','149','150','1156','1157','1718','1719','1720','1721','1722','1723'}
TYPES={'23','25','1043','1184','1700'}
DECOR={'location','list_start','list_end','funcformat','relabelformat','coerceformat'}

class Unproven(ValueError): pass

def require(ok,why):
 if not ok:raise Unproven(why)

def parse(text):
 require(isinstance(text,str) and len(text)<1000000,'unsupported tree input')
 tokens=re.findall(r'[^\s{}()[\]:]+|[{}()[\]:]',text);pos=0
 def value(depth=0):
  nonlocal pos
  require(depth<128 and pos<len(tokens),'truncated/deep tree');t=tokens[pos];pos+=1
  if t=='{':
   require(pos<len(tokens),'missing node kind');kind=tokens[pos];pos+=1;n={'node':kind}
   while pos<len(tokens) and tokens[pos]!='}':
    require(tokens[pos]==':' and pos+1<len(tokens),'missing field delimiter');pos+=1;k=tokens[pos];pos+=1
    require(k not in n,'duplicate node field');v=value(depth+1)
    if k=='constvalue' and pos<len(tokens) and tokens[pos]=='[':v={'length':v,'bytes':value(depth+1)}
    n[k]=v
   require(pos<len(tokens) and tokens[pos]=='}','unclosed node');pos+=1;return n
  if t in ('(','['):
   end=')' if t=='(' else ']';items=[]
   while pos<len(tokens) and tokens[pos]!=end:items.append(value(depth+1))
   require(pos<len(tokens),'unclosed list');pos+=1;return items
  require(t not in (')',']','}',':'),'unexpected token');return t
 result=value();require(pos==len(tokens),'trailing node input');return result

def shape(n):
 require(isinstance(n,dict) and n.get('node') in FIELDS,'unknown node kind')
 require(set(n)-{'node'}==FIELDS[n['node']],'unknown or missing node field')
 for k in DECOR & n.keys():
  require(isinstance(n[k],str) and re.fullmatch(r'-?\d+',n[k]),'invalid display/position field')
  if k.endswith('format'):require(n[k] in {'0','1','2','3'},'unknown coercion form')

def normal(n):
 shape(n);kind=n['node'];n=copy.deepcopy(n)
 if kind=='ARRAYCOERCEEXPR':
  a=n['arg'];e=n['elemexpr'];shape(a);shape(e);shape(e.get('arg'))
  require(a['node']=='ARRAYEXPR' and a['array_typeid']=='1015' and a['element_typeid']=='1043' and a['multidims']=='false','unsupported array coercion source')
  require((n['resulttype'],n['resulttypmod'],n['resultcollid'])==('1009','-1',a['array_collid']),'nonbinary/narrowing array target')
  require(e['node']=='RELABELTYPE' and e['resulttype']=='25' and e['resulttypmod']=='-1' and e['resultcollid']==n['resultcollid'],'unsupported element coercion')
  require(e['arg']=={'node':'CASETESTEXPR','typeId':'1043','typeMod':'-1','collation':'0'},'nonidentity array element input')
  elements=[]
  for item in a['elements']:
   shape(item);require(item['node']=='CONST' and item['consttype']=='1043' and item['consttypmod']=='-1' and item['constisnull']=='false','unsupported array literal')
   mapped=copy.deepcopy(e);mapped['arg']=item;elements.append(mapped)
  a.update(array_typeid='1009',element_typeid='25',elements=elements);return normal(a)
 if kind=='RELABELTYPE':
  shape(n['arg']);arg=n['arg'];source=arg.get('vartype',arg.get('consttype'))
  require(arg['node'] in {'VAR','CONST'} and source=='1043' and n['resulttype']=='25' and n['resulttypmod']=='-1','unsupported binary relabel')
  require(n['resultcollid']==arg.get('varcollid',arg.get('constcollid')),'collation-changing relabel')
 elif kind=='VAR':
  require(n['vartype'] in TYPES and n['varno']=='1' and n['varnosyn']=='1' and n['varlevelsup']=='0' and n['varreturningtype']=='0' and n['varnullingrels']==['b'],'unsupported Var binding')
 elif kind=='CONST':require(n['consttype'] in TYPES,'unsupported constant type')
 elif kind=='BOOLEXPR':require(n['boolop'] in {'and','or'} and len(n['args'])>=2,'unsupported Boolean expression')
 elif kind in {'OPEXPR','SCALARARRAYOPEXPR'}:
  require(n['opno'] in OPS and n['opfuncid'] in OPFUNCS,'unsupported operator')
  if kind=='OPEXPR':require(n['opresulttype']=='16' and n['opretset']=='false','non-scalar Boolean operator')
  else:require(n['opno']=='98' and n['opfuncid']=='67' and n['useOr']=='true' and n['hashfuncid']=='0' and n['negfuncid']=='0','unsupported ANY operator')
 elif kind=='FUNCEXPR':require(n['funcid'] in FUNCS and n['funcretset']=='false' and n['funcvariadic']=='false','unsupported/non-total function')
 elif kind=='NULLTEST':require(n['nulltesttype'] in {'0','1'} and n['argisrow']=='false','unsupported null test')
 elif kind=='ARRAYEXPR':require(n['array_typeid']=='1009' and n['element_typeid']=='25' and n['multidims']=='false','unsupported array')
 elif kind=='CASETESTEXPR':raise Unproven('standalone array placeholder')
 def walk(v):
  if isinstance(v,dict) and 'node' in v:return normal(v)
  if isinstance(v,list):return [walk(x) for x in v]
  return v
 result={k:walk(v) for k,v in n.items() if k not in DECOR}
 if kind=='BOOLEXPR' and result['boolop']=='and':
  args=[]
  for v in result['args']:
   if isinstance(v,dict) and v.get('node')=='BOOLEXPR' and v['boolop']=='and':args.extend(v['args'])
   else:args.append(v)
  result['args']=args
 return result

def equivalent(source,restored):
 # Full equality includes operator/function/type IDs, column bindings, null tests,
 # literal Datum bytes, collations, argument order, comparisons and thresholds.
 require(normal(parse(source))==normal(parse(restored)),'typed normal forms differ')
 return True

def rows(text):
 result={}
 for line in text.splitlines():
  if line.startswith('constraint\t'):
   x=json.loads(line.split('\t',1)[1]);k=tuple(x[:3]);require(k not in result,'duplicate constraint metadata');result[k]=x
 return result

def validate_server_version(capture):
 # QA F110-1 portability is separate from Arda's F110-1 trust-anchor finding.
 # Bind the display value to PostgreSQL's numeric release and complete build identity.
 version=capture['serverVersion'];identity=capture['serverIdentity']
 require(capture['serverVersionNumber']=='180007','unsupported PostgreSQL numeric version')
 require(isinstance(version,str) and re.fullmatch(r'18\.7(?: \(Debian 18\.7-[^()\r\n]+\))?',version),'unsupported PostgreSQL version')
 require(isinstance(identity,str) and identity.startswith('PostgreSQL '+version+' on '),'server version/build identity mismatch')
 platform=identity[len('PostgreSQL '+version+' on '):]
 require(re.fullmatch(r'(?:x86_64-windows, compiled by msvc-[^\r\n]+, 64-bit|x86_64-pc-linux-gnu, compiled by [^\r\n]+, 64-bit)',platform),'unsupported PostgreSQL build platform')
 if platform.startswith('x86_64-windows'):require(version=='18.7','unexpected Windows version decoration')

def review(capture):
 manifest=ROOT/'backend/src/main/resources/demo-admin/security-metadata-v2.txt'
 expected=TRUSTED_MANIFEST_SHA256;trusted=manifest.read_bytes()
 require(hashlib.sha256(trusted).hexdigest()==expected,'trusted source manifest digest mismatch')
 require(manifest.with_suffix('.sha256').read_text(encoding='ascii').strip()==expected,'adjacent checksum differs from pinned trust anchor')
 require(capture['sourceMetadata'].encode()==trusted,'source capture is not the trusted manifest')
 validate_server_version(capture)
 require(capture['sourceLocale']==capture['restoredLocale'],'database collation/locale mismatch')
 require(capture['varcharTextCast']=={'method':'b','source':'1043','target':'25','function':'0'},'varchar/text cast is not binary')
 a,b=rows(capture['sourceMetadata']),rows(capture['restoredMetadata']);require(a.keys()==b.keys(),'constraint set differs')
 strip=lambda text:[line for line in text.splitlines() if not line.startswith('constraint\t')]
 require(strip(capture['sourceMetadata'])==strip(capture['restoredMetadata']),'nonconstraint/security metadata differs')
 def checks(items):
  result={}
  for x in items:
   k=('public',x['table'],x['name']);require(k not in result,'duplicate captured CHECK');result[k]=x
  return result
 ca,cb=checks(capture['sourceChecks']),checks(capture['restoredChecks']);expectedkeys={k for k,v in a.items() if k[0]=='public' and v[3]=='c'}
 require(ca.keys()==cb.keys()==expectedkeys,'CHECK inventory differs')
 out=[]
 for k in a:
  if k not in ca:require(a[k]==b[k],'other constraint differs');continue
  x,y=ca[k],cb[k];require(a[k][:5]==b[k][:5] and x['validated'] and y['validated'],'constraint validation/authority differs')
  require(a[k][-1]==x['definition'] and b[k][-1]==y['definition'],'capture/manifest definition differs')
  require(x['columns']==y['columns'],'column type/collation binding differs')
  equivalent(x['tree'],y['tree'])
  changed=x['definition']!=y['definition']
  out.append({'table':k[1],'constraint':k[2],'textChanged':changed,'sourceExpression':x['expression'],'restoredExpression':y['expression'],
    'proof':'typed normal form equality; only presentation fields, pure AND association and binary array-map distribution are admitted',
    'status':'EQUIVALENT_IN_SUPPORTED_PG18_7_FRAGMENT','normalFormSha256':hashlib.sha256(json.dumps(normal(parse(x['tree'])),sort_keys=True).encode()).hexdigest()})
 require(sum(x['textChanged'] for x in out)==15,'unexpected changed CHECK inventory')
 return {'scope':'REVIEW_ONLY_NOT_PROVISIONING','status':'PROVEN_IN_SUPPORTED_FRAGMENT','restoredTargetAccepted':False,'provisioningFingerprintChanged':False,'sourceManifestSha256':expected,'checks':out}

def main():
 p=argparse.ArgumentParser(description=__doc__);p.add_argument('capture',type=Path);p.add_argument('output',type=Path);a=p.parse_args()
 try:r=review(json.loads(a.capture.read_text(encoding='utf-8')))
 except (Unproven,ValueError,KeyError,TypeError) as error:
  a.output.write_text(json.dumps({'status':'FAIL_UNPROVEN','restoredTargetAccepted':False,'error':str(error)},indent=2),encoding='utf-8');raise SystemExit(1)
 a.output.write_text(json.dumps(r,indent=2),encoding='utf-8')
if __name__=='__main__':main()
