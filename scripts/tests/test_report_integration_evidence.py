"""S4-05-A / #64: synthetic reporter fixtures, never hosted or PostgreSQL evidence."""
import copy
import hashlib
import importlib.util
import io
import json
from pathlib import Path
import stat
import sys
import tempfile
import unittest
import warnings
import xml.etree.ElementTree as ET
import zipfile

SCRIPTS = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(SCRIPTS))
spec = importlib.util.spec_from_file_location('integration_reporter', SCRIPTS / 'report_integration_evidence.py')
reporter = importlib.util.module_from_spec(spec)
spec.loader.exec_module(reporter)
HEAD = 'a' * 40
BASE = 'c' * 40
COMMIT = f'tree {"d" * 40}\nparent {BASE}\nparent {HEAD}\n\nSynthetic merge\n'.encode()
MERGE = hashlib.sha1(b'commit ' + str(len(COMMIT)).encode() + b'\0' + COMMIT).hexdigest()


class Fixture:
    def __init__(self, base, all_profiles=False):
        self.base = base
        self.inventory = reporter.ci.inventory(reporter.ROOT)
        self.manifest = {'schema_version': 1, 'identity': {
            'repository': 'example/sis', 'pr_head_sha': HEAD, 'tested_merge_sha': MERGE,
            'run_id': 100, 'report_attempt': 1, 'base_sha': BASE, 'pr_number': 1}, 'required_categories': ['integration'],
            'attempts': [], 'evidence': []}
        self.manifest['merge_commit'] = self.file('merge.commit', COMMIT)
        self.jobs = {'total_count': 0, 'jobs': []}
        profiles = self.inventory['profiles'] if all_profiles else ['postgres-it']
        for index, profile in enumerate(profiles):
            job_id = index + 1
            self.jobs['jobs'].append({'id': job_id, 'run_id': 100,
                'name': f'PostgreSQL integration ({profile})', 'status': 'completed',
                'conclusion': 'success', 'started_at': '2026-12-16T17:00:00Z',
                'completed_at': '2026-12-16T17:01:00Z'})
            entry = {'category': 'integration', 'profile': profile, 'execution_attempt': 1,
                     'job_id': job_id, 'report_job_id': job_id,
                     'checkout_log': self.file(f'checkout-{index}.log', self.checkout_log())}
            self.manifest['evidence'].append(entry)
            self.set_archive(entry, self.members(profile))
        self.jobs['total_count'] = len(self.jobs['jobs'])
        self.set_attempt(1, self.jobs)

    def checkout_log(self):
        return (f'2026-12-16T17:00:01Z [command]/usr/bin/git checkout --progress --force refs/remotes/pull/1/merge\n'
                f'2026-12-16T17:00:02Z HEAD is now at {MERGE[:7]} Merge {HEAD} into {BASE}\n'
                '2026-12-16T17:00:03Z [command]/usr/bin/git log -1 --format=%H\n'
                f'2026-12-16T17:00:04Z {MERGE}\n').encode()

    def file(self, name, raw):
        (self.base / name).write_bytes(raw)
        return {'path': name, 'sha256': hashlib.sha256(raw).hexdigest()}

    def json_file(self, name, data):
        return self.file(name, json.dumps(data).encode())

    def set_attempt(self, number, jobs):
        run = {'id': 100, 'run_attempt': number, 'head_sha': HEAD,
               'repository': {'full_name': 'example/sis'}, 'event': 'pull_request',
               'pull_requests': [{'number': 1, 'head': {'sha': HEAD}, 'base': {'sha': BASE}}]}
        item = {'attempt': number, 'run': self.json_file(f'run-{number}.json', run),
                'jobs': self.json_file(f'jobs-{number}.json', jobs)}
        self.manifest['attempts'] = [x for x in self.manifest['attempts'] if x['attempt'] != number] + [item]

    def members(self, profile):
        definition = self.inventory['definitions'][profile]
        members = {}
        for index, (name, count) in enumerate(definition['classes'].items()):
            suite = ET.Element('testsuite', name=name, tests=str(count), failures='0', errors='0', skipped='0')
            for number in range(count):
                case=definition.get('testcases',{}).get(name,[f'test-{n}' for n in range(count)])[number]
                ET.SubElement(suite, 'testcase', classname=name, name=case)
            members[f'failsafe-reports-TEST-{index}.xml'] = ET.tostring(suite)
        counts = {'tests': definition['expected'], 'failures': 0, 'errors': 0, 'skipped': 0,
                  'classes': definition['classes']}
        members['result.json'] = json.dumps({'profile': profile, 'expected': definition['expected'],
            'status': 'PASS', 'counts': counts, 'maven_exit': 0}).encode()
        return members

    def set_archive(self, entry, members=None, raw=None, duplicate=False, checksum_override=None):
        if raw is None:
            members = dict(members)
            members['SHA256SUMS'] = ''.join(
                hashlib.sha256(value).hexdigest() + '  ' + key + '\n'
                for key, value in sorted(members.items())).encode()
            if checksum_override:
                members['SHA256SUMS'] = checksum_override
            buffer = io.BytesIO()
            with zipfile.ZipFile(buffer, 'w') as archive:
                for name, value in members.items():
                    archive.writestr(name, value)
                if duplicate:
                    with warnings.catch_warnings():
                        warnings.simplefilter('ignore', UserWarning)
                        archive.writestr('result.json', members['result.json'])
            raw = buffer.getvalue()
        prefix = entry['profile']
        metadata = {'id': entry['job_id'] + 1000,
            'name': f'postgres-{prefix}-100-{entry["execution_attempt"]}',
            'digest': 'sha256:' + hashlib.sha256(raw).hexdigest(),
            'workflow_run': {'id': 100, 'head_sha': HEAD}}
        entry['artifact'] = {'zip': self.file(prefix + '.zip', raw),
                             'metadata': self.json_file(prefix + '-metadata.json', metadata)}

    def report(self):
        return reporter.generate(self.manifest, self.base)

    def row(self):
        return self.report()['results'][0]


class ReporterTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.base = Path(self.temp.name) / 'inputs'
        self.base.mkdir()
        self.f = Fixture(self.base)
        self.entry = self.f.manifest['evidence'][0]

    def tearDown(self):
        self.temp.cleanup()

    def test_complete_valid_inventory_counted_once(self):
        fixture = Fixture(self.base, all_profiles=True)
        report = fixture.report()
        self.assertEqual(report['status'], 'PASS')
        self.assertEqual(report['categories']['integration']['verified_tests'], 195)
        self.assertEqual(report['categories']['unit']['status'], 'MISSING EVIDENCE')
        self.assertEqual(len(report['results']), 11)

    def test_valid_partial_is_incomplete_not_not_run(self):
        report = self.f.report()
        self.assertEqual(self.f.row()['status'], 'PASS')
        self.assertEqual(report['status'], 'MISSING EVIDENCE')
        self.assertEqual(report['results'][1]['status'], 'MISSING EVIDENCE')
        self.assertIsNone(report['results'][1]['tests'])

    def test_corrupted_zip(self):
        self.f.set_archive(self.entry, raw=b'not a zip')
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_zip_crc_corruption(self):
        raw = bytearray((self.base / 'postgres-it.zip').read_bytes())
        offset = raw.index(b'<testsuite')
        raw[offset] ^= 1
        self.f.set_archive(self.entry, raw=bytes(raw))
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_member_checksum_mismatch(self):
        members = self.f.members('postgres-it')
        checksums = ''.join(('0' * 64 if name == 'result.json' else hashlib.sha256(data).hexdigest())
                            + '  ' + name + '\n' for name, data in sorted(members.items())).encode()
        self.f.set_archive(self.entry, members, checksum_override=checksums)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_input_checksum_mismatch(self):
        self.entry['artifact']['zip']['sha256'] = '0' * 64
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_artifact_digest_mismatch(self):
        metadata = json.loads((self.base / 'postgres-it-metadata.json').read_bytes())
        metadata['digest'] = 'sha256:' + '0' * 64
        self.entry['artifact']['metadata'] = self.f.json_file('wrong-metadata.json', metadata)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_stale_artifact_sha(self):
        metadata = json.loads((self.base / 'postgres-it-metadata.json').read_bytes())
        metadata['workflow_run']['head_sha'] = 'c' * 40
        self.entry['artifact']['metadata'] = self.f.json_file('stale.json', metadata)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_stale_run_sha(self):
        attempt = self.f.manifest['attempts'][0]
        data = json.loads((self.base / 'run-1.json').read_bytes())
        data['head_sha'] = 'c' * 40
        attempt['run'] = self.f.json_file('stale-run.json', data)
        with self.assertRaisesRegex(ValueError, 'Cross-SHA'):
            self.f.report()

    def test_wrong_tested_merge_sha(self):
        self.entry['checkout_log'] = self.f.file('wrong.log', (HEAD + '\n').encode())
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_realistic_checkout_rejects_base_substitution(self):
        base = 'c' * 40
        log = (f'2026-12-16T17:09:33.1656565Z HEAD is now at {MERGE[:7]} Merge {HEAD} into {base}\n'
               '2026-12-16T17:09:33.1699677Z [command]/usr/bin/git log -1 --format=%H\n'
               f'2026-12-16T17:09:33.1722068Z {MERGE}\n')
        self.entry['checkout_log'] = self.f.file('realistic.log', log.encode())
        self.f.manifest['identity']['tested_merge_sha'] = base
        with self.assertRaises(ValueError):
            self.f.report()

    def test_head_substitution_rejected(self):
        self.f.manifest['identity']['tested_merge_sha'] = HEAD
        with self.assertRaises(ValueError):
            self.f.report()

    def test_forged_merge_parents_rejected(self):
        raw = COMMIT.replace(BASE.encode(), ('e' * 40).encode())
        self.f.manifest['merge_commit'] = self.f.file('forged.commit', raw)
        with self.assertRaises(ValueError):
            self.f.report()

    def test_github_log_utf8_bom_accepted(self):
        self.entry['checkout_log'] = self.f.file('bom.log', b'\xef\xbb\xbf' + self.f.checkout_log())
        self.assertEqual(self.f.row()['status'], 'PASS')

    def test_mixed_checkout_source_rejected(self):
        log = self.f.checkout_log() + f'2026-12-16T17:00:05Z {HEAD}\n'.encode()
        self.entry['checkout_log'] = self.f.file('mixed.log', log)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_duplicate_checkout_execution_rejected(self):
        self.entry['checkout_log'] = self.f.file('duplicate.log', self.f.checkout_log() * 2)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_wrong_checkout_pr_rejected(self):
        self.entry['checkout_log'] = self.f.file('wrong-pr.log', self.f.checkout_log().replace(b'/1/merge', b'/2/merge'))
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_mutable_run_base_decoration_ignored(self):
        item = self.f.manifest['attempts'][0]
        run = reporter.json_data(reporter.checked_file(self.base, item['run']))
        run['pull_requests'][0]['base']['sha'] = HEAD
        item['run'] = self.f.json_file('bad-run.json', run)
        self.assertEqual(self.f.row()['status'], 'PASS')

    def remote_fetch(self, path, binary):
        if path.startswith('/git/commits/'):
            return {'sha': MERGE, 'parents': [{'sha': BASE}, {'sha': HEAD}], 'tree': {'sha': 'd' * 40}}
        if path.endswith('/logs'):
            return self.f.checkout_log()
        if path.startswith('/actions/artifacts/'):
            return reporter.json_data(reporter.checked_file(self.base, self.entry['artifact']['metadata']))
        if '/jobs?' in path:
            return self.f.jobs
        return reporter.json_data(reporter.checked_file(self.base, self.f.manifest['attempts'][0]['run']))

    def test_independent_remote_verification_passes(self):
        self.assertIn('GitHub API verified', reporter.verify_github(self.f.manifest, self.base, self.remote_fetch))

    def test_mutable_remote_repository_metadata_does_not_invalidate_execution(self):
        def fetch(path, binary):
            data = copy.deepcopy(self.remote_fetch(path, binary))
            if path.startswith('/actions/runs/') and '/jobs?' not in path:
                data['repository']['description'] = 'Updated after historical run'
                data['pull_requests'][0]['url'] = 'https://example.invalid/decoration'
            return data
        self.assertIn('GitHub API verified', reporter.verify_github(self.f.manifest, self.base, fetch))

    def test_remote_run_head_contradiction_rejected(self):
        def fetch(path, binary):
            data = copy.deepcopy(self.remote_fetch(path, binary))
            if path.startswith('/actions/runs/') and '/jobs?' not in path:
                data['head_sha'] = BASE
            return data
        with self.assertRaisesRegex(ValueError, 'Remote run identity'):
            reporter.verify_github(self.f.manifest, self.base, fetch)

    def test_consistent_local_forgery_rejected_by_remote_log(self):
        self.entry['checkout_log'] = self.f.file('forged.log', self.f.checkout_log() + b'forged content\n')
        with self.assertRaisesRegex(ValueError, 'Remote checkout log'):
            reporter.verify_github(self.f.manifest, self.base, self.remote_fetch)

    def test_remote_job_contradiction_rejected(self):
        def fetch(path, binary):
            data = copy.deepcopy(self.remote_fetch(path, binary))
            if '/jobs?' in path:
                data['jobs'][0]['started_at'] = '2026-12-16T17:05:00Z'
            return data
        with self.assertRaisesRegex(ValueError, 'Remote job'):
            reporter.verify_github(self.f.manifest, self.base, fetch)

    def test_remote_artifact_digest_contradiction_rejected(self):
        def fetch(path, binary):
            data = copy.deepcopy(self.remote_fetch(path, binary))
            if path.startswith('/actions/artifacts/'):
                data['digest'] = 'sha256:' + '0' * 64
            return data
        with self.assertRaisesRegex(ValueError, 'Remote artifact'):
            reporter.verify_github(self.f.manifest, self.base, fetch)

    def test_remote_merge_contradiction_rejected(self):
        def fetch(path, binary):
            return {'sha': MERGE, 'parents': [{'sha': HEAD}, {'sha': BASE}], 'tree': {'sha': 'd' * 40}}
        with self.assertRaisesRegex(ValueError, 'Remote merge'):
            reporter.verify_github(self.f.manifest, self.base, fetch)

    def test_inherited_success_uses_original_attempt(self):
        current = copy.deepcopy(self.f.jobs)
        current['jobs'][0]['id'] = 99
        self.f.set_attempt(2, current)
        self.f.manifest['identity']['report_attempt'] = 2
        self.entry['report_job_id'] = 99
        row = self.f.row()
        self.assertEqual(row['status'], 'PASS')
        self.assertTrue(row['provenance']['inherited'])
        self.assertEqual(row['tests'], 2)

    def test_changed_timestamp_is_not_inherited(self):
        current = copy.deepcopy(self.f.jobs)
        current['jobs'][0].update(id=99, started_at='2026-12-16T17:05:00Z', completed_at='2026-12-16T17:06:00Z')
        self.f.set_attempt(2, current)
        self.f.manifest['identity']['report_attempt'] = 2
        self.entry['report_job_id'] = 99
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_cannot_relabel_inherited_execution_as_attempt_two(self):
        current = copy.deepcopy(self.f.jobs)
        current['jobs'][0]['id'] = 99
        self.f.set_attempt(2, current)
        self.f.manifest['identity']['report_attempt'] = 2
        self.entry.update(execution_attempt=2, job_id=99, report_job_id=99)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_failed_execution_cannot_be_inherited(self):
        self.f.jobs['jobs'][0]['conclusion'] = 'failure'
        self.f.set_attempt(1, self.f.jobs)
        self.f.set_attempt(2, self.f.jobs)
        self.f.manifest['identity']['report_attempt'] = 2
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_mixed_artifact_attempt(self):
        self.entry['execution_attempt'] = 2
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_successful_rerun_has_new_execution_not_inherited(self):
        current = copy.deepcopy(self.f.jobs)
        current['jobs'][0].update(id=99, started_at='2026-12-16T17:05:00Z', completed_at='2026-12-16T17:06:00Z')
        self.f.jobs['jobs'][0]['conclusion'] = 'failure'
        self.f.set_attempt(1, self.f.jobs)
        self.f.set_attempt(2, current)
        self.f.manifest['identity']['report_attempt'] = 2
        self.entry.update(execution_attempt=2, job_id=99, report_job_id=99)
        self.f.set_archive(self.entry, self.f.members('postgres-it'))
        self.entry['checkout_log'] = self.f.file('rerun.log', self.f.checkout_log().replace(b'17:00:', b'17:05:'))
        row = self.f.row()
        self.assertEqual(row['status'], 'PASS')
        self.assertFalse(row['provenance']['inherited'])
        self.assertEqual(row['tests'], 2)

    def test_wrong_artifact_attempt_suffix(self):
        data = json.loads((self.base / 'postgres-it-metadata.json').read_bytes())
        data['name'] = 'postgres-postgres-it-100-2'
        self.entry['artifact']['metadata'] = self.f.json_file('wrong-attempt.json', data)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_duplicate_profile_rejected(self):
        self.f.manifest['evidence'].append(copy.deepcopy(self.entry))
        with self.assertRaisesRegex(ValueError, 'duplicate profile'):
            self.f.report()

    def test_missing_xml_is_missing_evidence_not_not_run(self):
        members = self.f.members('postgres-it')
        del members['failsafe-reports-TEST-0.xml']
        self.f.set_archive(self.entry, members)
        self.assertEqual(self.f.row()['status'], 'MISSING EVIDENCE')
        self.assertIsNone(self.f.row()['tests'])

    def test_unexpected_test_count(self):
        members = self.f.members('postgres-it')
        members['failsafe-reports-TEST-0.xml'] = members['failsafe-reports-TEST-0.xml'].replace(b'tests="2"', b'tests="3"')
        self.f.set_archive(self.entry, members)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_result_counts_disagree(self):
        members = self.f.members('postgres-it')
        data = json.loads(members['result.json'])
        data['counts']['tests'] = 100
        members['result.json'] = json.dumps(data).encode()
        self.f.set_archive(self.entry, members)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_boolean_count_is_not_numeric_zero(self):
        members = self.f.members('postgres-it')
        data = json.loads(members['result.json'])
        data['counts']['failures'] = False
        members['result.json'] = json.dumps(data).encode()
        self.f.set_archive(self.entry, members)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_duplicate_xml_suite(self):
        members = self.f.members('postgres-it')
        members['failsafe-reports-TEST-copy.xml'] = members['failsafe-reports-TEST-0.xml']
        self.f.set_archive(self.entry, members)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_missing_input_file_is_missing_evidence(self):
        (self.base / 'postgres-it.zip').unlink()
        self.assertEqual(self.f.row()['status'], 'MISSING EVIDENCE')

    def test_nonintegration_pass_cannot_be_asserted(self):
        self.f.manifest['evidence'].append({'category': 'unit', 'status': 'PASS'})
        with self.assertRaises(ValueError):
            self.f.report()

    def test_hidden_failure(self):
        members = self.f.members('postgres-it')
        tree = ET.fromstring(members['failsafe-reports-TEST-0.xml'])
        ET.SubElement(tree.find('testcase'), 'failure')
        members['failsafe-reports-TEST-0.xml'] = ET.tostring(tree)
        self.f.set_archive(self.entry, members)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_duplicate_test_identity(self):
        members = self.f.members('postgres-it')
        tree = ET.fromstring(members['failsafe-reports-TEST-0.xml'])
        tree.findall('testcase')[1].set('name', 'test-0')
        members['failsafe-reports-TEST-0.xml'] = ET.tostring(tree)
        self.f.set_archive(self.entry, members)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_unsafe_archive_paths(self):
        for name in ('../escape', '/absolute', 'C:/file', 'dir\\file', 'a//b', 'a/./b', 'NUL.txt', 'file.', 'x\x01', 'x\x85', 'x\u202e'):
            with self.subTest(name=name):
                members = self.f.members('postgres-it')
                members[name] = b'bad'
                self.f.set_archive(self.entry, members)
                self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_duplicate_zip_member(self):
        self.f.set_archive(self.entry, self.f.members('postgres-it'), duplicate=True)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_case_alias_zip_members(self):
        members = self.f.members('postgres-it')
        members['RESULT.json'] = members['result.json']
        self.f.set_archive(self.entry, members)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_symlink_archive_rejected(self):
        stream = io.BytesIO()
        with zipfile.ZipFile(stream, 'w') as archive:
            link = zipfile.ZipInfo('link')
            link.external_attr = (stat.S_IFLNK | 0o777) << 16
            archive.writestr(link, '../escape')
        self.f.set_archive(self.entry, raw=stream.getvalue())
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_malformed_xml(self):
        members = self.f.members('postgres-it')
        members['failsafe-reports-TEST-0.xml'] = b'<broken'
        self.f.set_archive(self.entry, members)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_dtd_xml_rejected(self):
        members = self.f.members('postgres-it')
        members['failsafe-reports-TEST-0.xml'] = b'<!DOCTYPE testsuite []>' + members['failsafe-reports-TEST-0.xml']
        self.f.set_archive(self.entry, members)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_malformed_json(self):
        members = self.f.members('postgres-it')
        members['result.json'] = b'{broken'
        self.f.set_archive(self.entry, members)
        self.assertEqual(self.f.row()['status'], 'FAIL')

    def test_duplicate_json_key(self):
        with self.assertRaises(ValueError):
            reporter.json_data('{"status":"FAIL","status":"PASS"}')

    def test_failed_runner_not_automatically_application_regression(self):
        members = {'result.json': json.dumps({'profile': 'postgres-it', 'expected': 2,
            'status': 'FAIL', 'counts': {}, 'maven_exit': 1,
            'error': 'Required Failsafe XML reports are missing'}).encode()}
        self.f.set_archive(self.entry, members)
        self.f.jobs['jobs'][0]['conclusion'] = 'failure'
        self.f.set_attempt(1, self.f.jobs)
        row = self.f.row()
        self.assertEqual(row['status'], 'FAIL')
        self.assertIsNone(row['tests'])
        self.assertNotIn('regression', row['detail'])

    def test_explicitly_skipped_job_not_run(self):
        self.f.jobs['jobs'][0]['conclusion'] = 'skipped'
        self.f.jobs['jobs'][0]['started_at'] = None
        self.f.jobs['jobs'][0]['completed_at'] = None
        self.f.set_attempt(1, self.f.jobs)
        self.assertEqual(self.f.row()['status'], 'NOT RUN')

    def test_missing_artifact_is_unknown_even_if_job_succeeded(self):
        del self.entry['artifact']
        row = self.f.row()
        self.assertEqual(row['status'], 'MISSING EVIDENCE')
        self.assertEqual(row['provenance']['job_conclusion'], 'success')

    def test_repeated_skip_is_not_an_inherited_success(self):
        self.f.jobs['jobs'][0].update(conclusion='skipped', started_at=None, completed_at=None)
        self.f.set_attempt(1, self.f.jobs)
        current = copy.deepcopy(self.f.jobs)
        current['jobs'][0]['id'] = 99
        self.f.set_attempt(2, current)
        self.f.manifest['identity']['report_attempt'] = 2
        self.entry.update(execution_attempt=2, job_id=99, report_job_id=99)
        row = self.f.row()
        self.assertEqual(row['status'], 'NOT RUN')
        self.assertFalse(row['provenance']['inherited'])

    def test_incomplete_job_snapshot_rejected(self):
        self.f.jobs['total_count'] = 99
        self.f.set_attempt(1, self.f.jobs)
        with self.assertRaises(ValueError):
            self.f.report()

    def test_cli_reports_and_never_overwrites(self):
        manifest = self.base / 'manifest.json'
        manifest.write_text(json.dumps(self.f.manifest), encoding='utf-8')
        output = self.base.parent / 'output'
        before = (self.base / 'postgres-it.zip').read_bytes()
        args = ['--offline', '--manifest', str(manifest), '--output', str(output)]
        self.assertEqual(reporter.main(args), 1)
        report = json.loads((output / 'report.json').read_bytes())
        self.assertEqual(report['status'], 'MISSING EVIDENCE')
        self.assertIn('unknown', (output / 'report.md').read_text())
        self.assertEqual((self.base / 'postgres-it.zip').read_bytes(), before)
        with self.assertRaises(ValueError):
            reporter.main(args)

    def test_cli_require_complete_never_claims_other_categories_pass(self):
        fixture = Fixture(self.base, all_profiles=True)
        manifest = self.base / 'manifest.json'
        manifest.write_text(json.dumps(fixture.manifest), encoding='utf-8')
        output = self.base.parent / 'complete'
        self.assertEqual(reporter.main(['--offline', '--manifest', str(manifest), '--output', str(output), '--require-complete']), 1)
        self.assertEqual(json.loads((output / 'report.json').read_bytes())['status'], 'MISSING EVIDENCE')

    def test_markdown_escapes_untrusted_cells(self):
        self.assertEqual(reporter.cell('<x>|\n'), '&lt;x&gt;\\| ')


if __name__ == '__main__':
    unittest.main()
