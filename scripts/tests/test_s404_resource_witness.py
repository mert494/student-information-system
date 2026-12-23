"""Observer unit fixtures only; real Docker/PG observations are separate evidence."""
import copy,datetime,importlib.util,json,unittest
from pathlib import Path
spec=importlib.util.spec_from_file_location('witness',Path(__file__).parents[1]/'s404_resource_witness.py');w=importlib.util.module_from_spec(spec);spec.loader.exec_module(w)

class WitnessTests(unittest.TestCase):
 def setUp(self):
  self.expected=dict(jdbcTarget='jdbc:postgresql://postgres:5432/sis_candidate',database='sis_candidate',systemIdentifier='123456',serverVersion=180007,recovery=False,project='test',containerId='a'*64,volumeName='test-data',volumeCreatedAt='2026-12-23T00:00:00Z',networkId='b'*64,imageId='sha256:'+'c'*64,imageDigest=w.DIGEST)
  e=self.expected
  self.objects={'container':dict(Id=e['containerId'],Image=e['imageId'],State=dict(Running=True,Health=dict(Status='healthy')),Config=dict(Labels={'com.docker.compose.project':'test','com.docker.compose.service':'postgres'}),HostConfig=dict(PortBindings={}),NetworkSettings=dict(Ports={'5432/tcp':None},Networks={'test':dict(NetworkID=e['networkId'])}),Mounts=[dict(Type='volume',Name=e['volumeName'],Destination='/var/lib/postgresql')]),'volume':dict(Name=e['volumeName'],CreatedAt=e['volumeCreatedAt'],Driver='local',Labels={'com.docker.compose.project':'test'}),'network':dict(Id=e['networkId'],Labels={'com.docker.compose.project':'test'},Containers={e['containerId']:{}}),'image':dict(Id=e['imageId'],RepoDigests=[w.DIGEST])}
 def run_observer(self):return w.observe(self.expected,'d'*32,self.expected['containerId'],read=lambda kind,identifier:self.objects[kind],read_database=lambda container,database:{key:self.expected[key] for key in ['database','systemIdentifier','serverVersion','recovery']},now=datetime.datetime(2026,12,24,tzinfo=datetime.timezone.utc))
 def test_exact_independent_observation_is_short_lived_and_contains_no_credentials(self):
  result=self.run_observer();self.assertFalse(result['postgresPublished']);self.assertEqual('2026-12-24T00:01:00Z',result['expiresAt']);self.assertNotIn('password',json.dumps(result).lower())
 def test_mutated_and_copied_resources_are_denied(self):
  mutations=[lambda x:x['container'].update(Id='e'*64),lambda x:x['container'].update(Image='sha256:'+'e'*64),lambda x:x['volume'].update(CreatedAt='2026-12-24T00:00:00Z'),lambda x:x['volume'].update(Name='copied'),lambda x:x['container']['HostConfig'].update(PortBindings={'5432/tcp':[{'HostPort':'5432'}]}),lambda x:x['container']['Config']['Labels'].update({'com.docker.compose.project':'other'}),lambda x:x['network'].update(Id='e'*64),lambda x:x['image'].update(RepoDigests=['wrong']),lambda x:x['container']['Mounts'][0].update(Destination='/copied')]
  original=copy.deepcopy(self.objects)
  for mutate in mutations:
   with self.subTest(mutation=mutate):
    self.objects=copy.deepcopy(original);mutate(self.objects)
    with self.assertRaises(ValueError):self.run_observer()
 def test_missing_registry_and_duplicate_fields_are_denied(self):
  self.expected.pop('volumeName')
  with self.assertRaises(ValueError):self.run_observer()
  with self.assertRaises(ValueError):json.loads('{"project":"a","project":"b"}',object_pairs_hook=w.strict_object)
 def test_database_observation_is_mandatory(self):
  with self.assertRaises(ValueError):w.observe(self.expected,'d'*32,self.expected['containerId'],read=lambda kind,identifier:self.objects[kind])
