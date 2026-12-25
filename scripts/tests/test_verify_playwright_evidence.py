"""Synthetic verifier fixtures only; never evidence for actual SIS product execution."""
from copy import deepcopy
from datetime import datetime, timedelta, timezone
import json
import os
from pathlib import Path
import sys
import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from verify_playwright_evidence import verify

class PlaywrightEvidenceTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.directory = Path(self.temp.name)
        self.nonce = '11111111-1111-4111-8111-111111111111'
        self.head = 'a' * 40
        now = datetime.now(timezone.utc)
        start = (now - timedelta(seconds=2)).isoformat()
        end = now.isoformat()
        identity = dict(schemaVersion=1, kind='product-anonymous', runId='unit-positive', invocationId=self.nonce, headSha=self.head)
        specs = [dict(title=name, file='auth-anonymous.spec.ts', ok=True, tests=[dict(projectName='product-chromium', expectedStatus='passed', status='expected', results=[dict(retry=0, status='passed', errors=[])])]) for name in ['E2E-02-b', 'E2E-02-d']]
        self.valid = {
            'run.json': dict(identity, startedAt=start, preflight=dict(accountCount=0, sessionCount=0), postflight=dict(accountCount=0, sessionCount=0)),
            'execution.json': dict(identity, completedAt=end, executed=True, status='passed', retries=0, workers=1, cases=[dict(title=name, project='product-chromium', retry=0, status='passed') for name in ['E2E-02-b', 'E2E-02-d']]),
            'results.json': dict(config=dict(argv=['test'], metadata={key:identity[key] for key in ['runId','invocationId','headSha']}, workers=1, projects=[dict(name='product-chromium', retries=0, repeatEach=1)]), stats=dict(startTime=start, expected=2, skipped=0, unexpected=0, flaky=0), suites=[dict(file='auth-anonymous.spec.ts', specs=specs)]),
            'junit.xml': f'<testsuites id="{self.nonce}" tests="2" failures="0" errors="0" skipped="0"><testsuite name="auth-anonymous.spec.ts" hostname="product-chromium" timestamp="{start}" tests="2"><testcase name="E2E-02-b" classname="auth-anonymous.spec.ts"/><testcase name="E2E-02-d" classname="auth-anonymous.spec.ts"/></testsuite></testsuites>'}
    def write(self, data):
        for name in [*self.valid, 'inactive-proof.json']:
            (self.directory/name).unlink(missing_ok=True)
        for name,value in data.items():
            (self.directory/name).write_text(value if isinstance(value,str) else json.dumps(value),encoding='utf-8')
    def check(self):
        return verify(self.directory,'unit-positive',self.nonce,self.head)
    def test_complete_exact_execution_passes(self):
        self.write(self.valid);self.assertEqual(2,self.check())
    def test_owned_runtime_configuration_isolation(self):
        result=subprocess.run(['node','--test',str(Path(__file__).with_name('product_runtime_env.test.mjs'))],capture_output=True,text=True)
        self.assertEqual(0,result.returncode,result.stdout+result.stderr)
    def test_bad_execution_json_vectors_are_rejected(self):
        mutations = {
            'retry-config': lambda d:d['results.json']['config']['projects'][0].update(retries=1),
            'repeat': lambda d:d['results.json']['config']['projects'][0].update(repeatEach=2),
            'retry-result': lambda d:d['results.json']['suites'][0]['specs'][0]['tests'][0]['results'][0].update(retry=1),
            'skipped': lambda d:d['results.json']['stats'].update(skipped=1),
            'flaky': lambda d:d['results.json']['stats'].update(flaky=1),
            'failed': lambda d:d['results.json']['stats'].update(unexpected=1),
            'discovery': lambda d:d['results.json']['config'].update(argv=['test','--list']),
            'no-execution-marker': lambda d:d['execution.json'].update(executed=False),
            'failed-marker': lambda d:d['execution.json'].update(status='failed'),
            'stale-run': lambda d:d['execution.json'].update(runId='old-run'),
            'stale-invocation': lambda d:d['execution.json'].update(invocationId='old'),
            'stale-json': lambda d:d['results.json']['config']['metadata'].update(invocationId='old'),
            'foreign-sha': lambda d:d['run.json'].update(headSha='b'*40),
            'nonempty-fixture': lambda d:d['run.json']['preflight'].update(accountCount=1),
            'db-mutation': lambda d:d['run.json']['postflight'].update(sessionCount=1),
            'dropped': lambda d:d['results.json']['suites'][0]['specs'].pop(),
            'duplicate': lambda d:d['results.json']['suites'][0]['specs'][1].update(title='E2E-02-b'),
            'foreign-case': lambda d:d['results.json']['suites'][0]['specs'][1].update(title='Foreign'),
            'foreign-project': lambda d:d['results.json']['config']['projects'][0].update(name='other'),
            'extra-suite': lambda d:d['results.json']['suites'].append(dict(file='foreign',specs=[])),
            'missing-xml': lambda d:d.pop('junit.xml'),
            'missing-json': lambda d:d.pop('results.json'),
            'missing-marker': lambda d:d.pop('execution.json'),
            'invalid-json': lambda d:d.update({'results.json':'not JSON'})}
        for name,mutate in mutations.items():
            with self.subTest(name=name):
                data=deepcopy(self.valid);mutate(data);self.write(data)
                with self.assertRaises(Exception):self.check()
    def test_bad_xml_vectors_are_rejected(self):
        xml=self.valid['junit.xml']
        variants=[xml.replace(self.nonce,'old'),xml.replace('tests="2"','tests="3"',1),xml.replace('failures="0"','failures="1"'),
                  xml.replace('skipped="0"','skipped="1"'),xml.replace('/></testsuite>','><skipped/></testcase></testsuite>'),
                  xml.replace('E2E-02-d','E2E-02-b'),xml.replace('classname="auth-anonymous.spec.ts"','classname="foreign"'),
                  xml.replace('product-chromium','foreign'),xml.replace('</testsuites>','<testsuite name="foreign" tests="0"/></testsuites>'),
                  '<!DOCTYPE testsuites>'+xml,'<testsuites']
        for index,value in enumerate(variants):
            with self.subTest(index=index):
                data=deepcopy(self.valid);data['junit.xml']=value;self.write(data)
                with self.assertRaises(Exception):self.check()
    def test_stale_file_even_with_current_invocation_is_rejected(self):
        self.write(self.valid);os.utime(self.directory/'junit.xml',(0,0))
        with self.assertRaisesRegex(ValueError,'stale junit'):self.check()


class GradeEvidenceTest(unittest.TestCase):
    setUp = PlaywrightEvidenceTest.setUp
    write = PlaywrightEvidenceTest.write
    check = PlaywrightEvidenceTest.check
    # Reuse the anonymous fixture builder, not its hardcoded two-case test methods.
    def grade_fixture(self):
        data = deepcopy(self.valid)
        inventory = json.loads((Path(__file__).resolve().parents[1] / 'grade_product_inventory.json').read_text())
        names, file, project = inventory['cases'], inventory['file'], inventory['project']
        digest = 'c' * 64
        for key in ['run.json', 'execution.json']:
            data[key].update(kind=inventory['kind'], sourceDigest=digest)
        data['run.json'].update(preflight=inventory['fixture']['preflight'], postflight=inventory['fixture']['postflight'], provisioningAccepted=False, cliActivated=False)
        report = data['results.json']
        report['config']['metadata']['sourceDigest'] = digest
        report['config']['projects'][0]['name'] = project
        report['stats']['expected'] = len(names)
        report['suites'] = [dict(file=file, specs=[dict(title=name, file=file, ok=True, tests=[dict(projectName=project, expectedStatus='passed', status='expected', results=[dict(retry=0, status='passed', errors=[])])]) for name in names])]
        data['execution.json']['cases'] = [dict(title=name, project=project, retry=0, status='passed') for name in names]
        start = data['run.json']['startedAt']
        root = ET.Element('testsuites', id=self.nonce, tests=str(len(names)), failures='0', errors='0', skipped='0')
        suite = ET.SubElement(root, 'testsuite', name=file, hostname=project, timestamp=start, tests=str(len(names)))
        for name in names: ET.SubElement(suite, 'testcase', name=name, classname=file)
        data['junit.xml'] = ET.tostring(root, encoding='unicode')
        data['inactive-proof.json'] = dict(schemaVersion=1,runId='unit-positive',invocationId=self.nonce,headSha=self.head,sourceDigest=digest,testId=names[-1],
            offeringInactive=True,activeDraftSetupCreated=True,ui403Observed=True,studentPublishedSnapshotPreserved=True,otherStudentItemsEmpty=True,
            snapshotSha256=digest,uiWrites=2,previousFiveCounts=inventory['fixture']['originalFivePostflight'],operations=[dict(operation=name,status=403,code='FORBIDDEN',beforeSha256=digest,afterSha256=digest) for name in ['create','update','publish','republish']])
        return data

    def test_grade_exact_inventory_execution_passes(self):
        self.write(self.grade_fixture())
        self.assertEqual(6, verify(self.directory, 'unit-positive', self.nonce, self.head, 'grade'))
        with self.assertRaises(ValueError): self.check()  # anonymous default must stay strict

    def test_grade_fixture_and_source_negatives(self):
        mutations = [
            lambda d:d['run.json'].update(provisioningAccepted=True),
            lambda d:d['run.json'].update(cliActivated=True),
            lambda d:d['run.json']['preflight'].update(accountCount=0),
            lambda d:d['run.json']['postflight'].update(auditCount=8),
            lambda d:d['run.json']['postflight'].update(sessionCount=10),
            lambda d:d['run.json'].update(sourceDigest=''),
            lambda d:d['execution.json'].update(sourceDigest='d'*64),
            lambda d:d['results.json']['config']['metadata'].update(sourceDigest='d'*64),
            lambda d:d['results.json']['config']['projects'][0].update(retries=1),
            lambda d:d['results.json']['config']['projects'][0].update(repeatEach=2),
            lambda d:d['results.json']['suites'][0]['specs'].pop(),
            lambda d:d['results.json']['suites'][0]['specs'][1].update(title=d['results.json']['suites'][0]['specs'][0]['title']),
            lambda d:d['execution.json'].update(executed=False),
            lambda d:d['execution.json'].update(invocationId='old'),
            lambda d:d['results.json']['stats'].update(skipped=1),
            lambda d:d.pop('execution.json'),
            lambda d:d.pop('junit.xml'),
            lambda d:d.update({'junit.xml':d['junit.xml'].replace(self.nonce,'old')})]
        for index, mutate in enumerate(mutations):
            with self.subTest(index=index):
                data=self.grade_fixture();mutate(data);self.write(data)
                with self.assertRaises(Exception): verify(self.directory,'unit-positive',self.nonce,self.head,'grade')

    def test_inactive_proof_negatives_fail_closed(self):
        mutations = [
            lambda d:d.pop('inactive-proof.json'),
            lambda d:d['inactive-proof.json'].update(headSha='b'*40),
            lambda d:d['inactive-proof.json'].update(studentPublishedSnapshotPreserved=False),
            lambda d:d['inactive-proof.json'].update(ui403Observed=False),
            lambda d:d['inactive-proof.json'].update(uiWrites=3),
            lambda d:d['inactive-proof.json']['previousFiveCounts'].update(auditCount=7),
            lambda d:d['inactive-proof.json']['operations'].pop(),
            lambda d:d['inactive-proof.json']['operations'][0].update(status=201),
            lambda d:d['inactive-proof.json']['operations'][0].update(code='CONFLICT'),
            lambda d:d['inactive-proof.json']['operations'][0].update(afterSha256='d'*64),
        ]
        for index,mutate in enumerate(mutations):
            with self.subTest(index=index):
                data=self.grade_fixture();mutate(data);self.write(data)
                with self.assertRaises(Exception):verify(self.directory,'unit-positive',self.nonce,self.head,'grade')
        self.write(self.grade_fixture());os.utime(self.directory/'inactive-proof.json',(0,0))
        with self.assertRaisesRegex(ValueError,'stale INACTIVE proof'):verify(self.directory,'unit-positive',self.nonce,self.head,'grade')

    def test_previous_five_cases_alone_are_not_six_case_evidence(self):
        data=self.grade_fixture();data['results.json']['suites'][0]['specs'].pop()
        data['results.json']['stats']['expected']=5;data['execution.json']['cases'].pop()
        tree=ET.fromstring(data['junit.xml']);tree.set('tests','5');suite=tree.find('testsuite');suite.set('tests','5');suite.remove(suite.findall('testcase')[-1])
        data['junit.xml']=ET.tostring(tree,encoding='unicode');self.write(data)
        with self.assertRaises(ValueError):verify(self.directory,'unit-positive',self.nonce,self.head,'grade')
