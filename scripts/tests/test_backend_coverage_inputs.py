"""Coverage-bundle integrity controls only; these are not application coverage or DB evidence."""
import copy
import hashlib
import json
from pathlib import Path
import sys
import tempfile
import unittest
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from verify_backend_coverage_inputs import tree_digest, verify


class BackendCoverageInputTests(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory(); self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name); self.data = self.root/'data'; self.data.mkdir()
        for folder,name in [('backend/target/classes','Sample.class'),('backend/src/main/java','Sample.java')]:
            p = self.root/folder/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(b'synthetic identity fixture, never executed')
        self.classes = tree_digest(self.root/'backend/target/classes','*.class')
        self.definition = {'profile':{'classes':{'ProductCheck':1}}};self.security = {'classes':{'ProductCheck':1}}
        self.metadata = {'schemaVersion':1,'compiledClassesSha256':self.classes,
            'backendMainSha256':tree_digest(self.root/'backend/src/main/java','*.java'),'records':[]}
        for label in ['unit','profile','security']:
            p = self.data/(label+'.exec');p.write_bytes(b'not an execution file: validator fixture only')
            self.metadata['records'].append({'label':label,'file':p.name,'sha256':hashlib.sha256(p.read_bytes()).hexdigest(),
                'compiledClassesSha256':self.classes,'mavenExit':0,'cases':[{'class':'UnitTest' if label=='unit' else 'ProductCheck','name':'behavior','status':'PASS'}]})
    def check(self):
        (self.data/'COVERAGE_INPUTS.json').write_text(json.dumps(self.metadata),encoding='utf-8')
        return verify(self.root,self.data,self.definition,self.security)
    def test_overlapping_suite_cases_are_not_added_twice(self):
        result = self.check();self.assertEqual((3,2,1),(result['testExecutions'],result['uniqueTestcases'],result['duplicateExecutionsNotCountedAgain']))
    def test_failed_security_case_is_not_hidden_by_the_earlier_passing_execution(self):
        self.metadata['records'][-1]['cases'][0]['status']='ERROR';self.metadata['records'][-1]['mavenExit']=1
        result=self.check();self.assertEqual('FAIL',result['testStatus']);self.assertEqual(1,result['uniqueResults']['ERROR']);self.assertEqual(['security'],result['failedSuites'])
    def test_missing_or_duplicate_suite_rejected(self):
        original=copy.deepcopy(self.metadata)
        for records in [original['records'][:-1],original['records']+[original['records'][0]]]:
            self.metadata['records']=records
            with self.assertRaises(ValueError):self.check()
    def test_changed_execution_bytes_rejected(self):
        (self.data/'profile.exec').write_bytes(b'changed')
        with self.assertRaisesRegex(ValueError,'execution data'):self.check()
    def test_different_compiled_classes_rejected(self):
        (self.root/'backend/target/classes/Sample.class').write_bytes(b'different class')
        with self.assertRaisesRegex(ValueError,'compiled classes'):self.check()
    def test_unbuilt_classes_rejected(self):
        (self.root/'backend/target/classes/Sample.class').unlink()
        with self.assertRaisesRegex(ValueError,'classes missing'):self.check()
    def test_undeclared_data_cannot_silently_enter_merge(self):
        (self.data/'extra.exec').write_bytes(b'other source')
        with self.assertRaisesRegex(ValueError,'Undeclared'):self.check()
    def test_changed_testcase_and_path_traversal_rejected(self):
        self.metadata['records'][1]['cases'][0]['class']='SubstitutedCheck'
        with self.assertRaisesRegex(ValueError,'inventory'):self.check()
        self.metadata['records'][1]['cases'][0]['class']='ProductCheck';self.metadata['records'][1]['file']='../profile.exec'
        with self.assertRaisesRegex(ValueError,'Unsafe'):self.check()


if __name__=='__main__':unittest.main()
