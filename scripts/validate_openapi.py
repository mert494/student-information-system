"""#52 review6304236739: offline-local-ref OpenAPI structure, semantics and real DTO examples.
Install isolated tooling from scripts/openapi-validation-requirements.txt; no Maven dependency changes.
"""
import argparse,copy,json,re,warnings
from datetime import datetime,timezone
from pathlib import Path
from importlib.metadata import version
import yaml
from openapi_spec_validator import validate
from jsonschema import FormatChecker
from openapi_schema_validator import OAS30Validator
with warnings.catch_warnings():
 warnings.simplefilter('ignore',DeprecationWarning)
 from jsonschema import RefResolver

class UniqueLoader(yaml.SafeLoader):
 def construct_mapping(self,node,deep=False):
  keys=[self.construct_object(k,deep=deep) for k,_ in node.value]
  if len(set(keys))!=len(keys):raise ValueError('Duplicate YAML key')
  return super().construct_mapping(node,deep)

def rules(doc):
 assert doc['openapi']=='3.0.3'
 assert doc['security']==[{'bearerAuth':[]}]
 error=doc['components']['schemas']['Error'];fields={'code','message','details','requestId'}
 assert set(error['properties'])==set(error['required'])==fields and error['additionalProperties'] is False
 assert error['properties']['details']['type']=='array' and error['properties']['details']['items']['type']=='string'
 assert error['properties']['requestId']['format']=='uuid'
 for schema,immutable in [('StudentPatch','studentNumber'),('CoursePatch','courseCode')]:
  patch=doc['components']['schemas'][schema];assert not patch.get('required') and immutable not in patch['properties'] and patch['additionalProperties'] is False
 for path,item in doc['paths'].items():
  assert path=='/health' or path.startswith('/api/v1/')
  assert not any(word in path.lower() for word in ('cancel','section','sessions'))
  if any(word in path.lower() for word in ('grade','registrations','/instructor/')):
   prefix='/api/v1/instructor/course-offerings';grade=prefix+'/{offeringId}/registrations/{registrationId}/grade'
   allowed={prefix:{'get'},prefix+'/{offeringId}/students':{'get'},grade:{'get','put'},grade+'/publication':{'post'},'/api/v1/me/grades':{'get'}}
   assert path in allowed and set(item)==allowed[path], 'Only canonical Grade/Instructor routes are permitted'
  for method,op in item.items():
   public=(method,path) in [('get','/health'),('post','/api/v1/auth/login')]
   if public:assert op.get('security')==[]
   else:assert 'security' not in op and op.get('x-roles') and set(op['x-roles'])<={'ADMIN','STUDENT','INSTRUCTOR'}
   if method=='post' and path.endswith('/logout'):assert 'requestBody' not in op and '204' in op['responses']
 assert 'Enrollment cancellation' in doc['x-scope']['deferred'] and 'Section' in doc['x-scope']['out_of_mvp']
 def local(value):
  if isinstance(value,dict):
   if '$ref' in value:assert value['$ref'].startswith('#/'),'No remote reference fetches permitted'
   for v in value.values():local(v)
  elif isinstance(value,list):
   for v in value:local(v)
 local(doc)

def validate_examples(doc,fixtures=None):
 resolver=RefResolver.from_schema(doc);count=0
 def check(schema,example):
  nonlocal count
  OAS30Validator(schema,resolver=resolver,format_checker=FormatChecker()).validate(example);count+=1
 def visit(value):
  if isinstance(value,dict):
   if 'schema' in value and 'example' in value:check(value['schema'],value['example'])
   if 'schema' in value and 'examples' in value:
    for example in value['examples'].values():check(value['schema'],example['value'])
   for child in value.values():visit(child)
  elif isinstance(value,list):
   for child in value:visit(child)
 visit(doc)
 if fixtures:
  for name,example in fixtures.items():check({'$ref':'#/components/schemas/'+name},example)
 return count

def check(doc,fixtures=None):
 rules(doc);validate(doc);return validate_examples(doc,fixtures)

def validate_http_errors(doc,path):
 evidence=json.loads(path.read_text(encoding='utf-8'))
 assert evidence['scope']=='REAL_HTTP_POSTGRESQL' and evidence['runId']
 start=datetime.fromisoformat(evidence['startedAt'].replace('Z','+00:00'));end=datetime.fromisoformat(evidence['finishedAt'].replace('Z','+00:00'))
 assert start<=end<=datetime.now(timezone.utc) and (datetime.now(timezone.utc)-start).total_seconds()<3600,'Stale HTTP evidence'
 rows=evidence['responses'];assert rows,'No real HTTP error responses'
 resolver=RefResolver.from_schema(doc);seen=set();count=0
 for row in rows:
  # Alias-denial probes deliberately exercise routes outside the contract.
  matches=[item for route,item in doc['paths'].items() if re.fullmatch(re.sub(r'\{[^}]+\}',r'[^/]+',route),row['path']) and row['method'].lower() in item]
  if not matches:continue
  op=matches[0][row['method'].lower()];response=op['responses'][str(row['status'])]
  if '$ref' in response:response=doc['components']['responses'][response['$ref'].rsplit('/',1)[-1]]
  schema=response['content']['application/json']['schema']
  OAS30Validator(schema,resolver=resolver,format_checker=FormatChecker()).validate(row['body'])
  seen.add((row['status'],row['body']['code']));count+=1
 assert {(409,'INVALID_STATE'),(428,'PRECONDITION_REQUIRED'),(409,'CONFLICT')}<=seen,'Required Grade HTTP errors missing'
 return count

def self_test(doc):
 mutations={
  'missing_requestId':lambda d:d['components']['schemas']['Error']['required'].remove('requestId'),
  'unsafe_details_type':lambda d:d['components']['schemas']['Error']['properties']['details'].update(type='string'),
  'immutable_patch_field':lambda d:d['components']['schemas']['StudentPatch']['properties'].update(studentNumber={'type':'string'}),
  'public_business_route':lambda d:d['paths']['/api/v1/students']['get'].update(security=[]),
  'missing_schema_reference':lambda d:d['paths']['/api/v1/students']['get']['responses']['200']['content']['application/json'].update(schema={'$ref':'#/components/schemas/Missing'}),
  'offset_free_timestamp':lambda d:d['paths']['/api/v1/course-offerings']['post']['requestBody']['content']['application/json']['example'].update(enrollmentStart='2026-12-14T12:00:00'),
  'grade_alias':lambda d:d['paths'].update({'/api/v1/grades':{'post':{}}}),
  'missing_invalid_state':lambda d:d['components']['schemas']['Error']['properties']['code']['enum'].remove('INVALID_STATE'),
  'missing_precondition_required':lambda d:d['components']['schemas']['Error']['properties']['code']['enum'].remove('PRECONDITION_REQUIRED'),
 }
 for name,mutate in mutations.items():
  bad=copy.deepcopy(doc);mutate(bad)
  try:check(bad)
  except Exception:continue
  raise AssertionError('Negative control was accepted: '+name)
 return list(mutations)

def main():
 p=argparse.ArgumentParser(description=__doc__);p.add_argument('document',type=Path);p.add_argument('--fixtures',type=Path);p.add_argument('--self-test',action='store_true');p.add_argument('--http-errors',type=Path);a=p.parse_args()
 doc=yaml.load(a.document.read_text(encoding='utf-8'),Loader=UniqueLoader)
 fixtures=json.loads(a.fixtures.read_text(encoding='utf-8')) if a.fixtures else None
 examples=check(doc,fixtures);negative=self_test(doc) if a.self_test else []
 if a.http_errors:print(json.dumps({'real_http_postgresql_errors_validated':validate_http_errors(doc,a.http_errors)}))
 print(json.dumps({'status':'PASS','paths':len(doc['paths']),'operations':sum(len(v) for v in doc['paths'].values()),'schemas':len(doc['components']['schemas']),'validated_examples':examples,'negative_controls':negative,'tools':{n:version(n) for n in ('openapi-spec-validator','PyYAML','jsonschema')},'scope':'Contract conformance only, not database/runtime or independent approval'}))
if __name__=='__main__':main()
