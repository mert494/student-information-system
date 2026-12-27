"""AD-CI-01 report/inventory/orchestration fixtures; NOT PostgreSQL or hosted CI evidence."""
import copy
import importlib.util
import json
import os
from pathlib import Path
import tempfile
import time
import types
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET

SCRIPTS = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location('postgres_ci', SCRIPTS / 'run_postgres_ci.py')
ci = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ci)
CONTRACT = json.loads(ci.CONTRACT.read_text())
FOUNDATION = 'com.example.sis.persistence.PostgresPersistenceIT'
DEMO = 'demo-admin-persistence-it'


def report(folder, name=FOUNDATION, count=2, filename=None):
    folder.mkdir(parents=True, exist_ok=True)
    suite = ET.Element('testsuite', name=name, tests=str(count), failures='0', errors='0', skipped='0')
    for number in range(count):
        ET.SubElement(suite, 'testcase', classname=name, name='case[' + str(number) + ']')
    path = folder / (filename or ('TEST-' + name + '.xml'))
    ET.ElementTree(suite).write(path, encoding='utf-8')
    return path


def fixture(root, snapshot):
    selected = CONTRACT['snapshots'][snapshot]
    pom = ET.Element('project', xmlns=ci.NS['m'])
    profiles = ET.SubElement(pom, 'profiles')
    for name in selected['profiles']:
        definition = ci.snapshot_definitions(CONTRACT, snapshot)[name]
        profile = ET.SubElement(profiles, 'profile')
        ET.SubElement(profile, 'id').text = name
        plugin = ET.SubElement(ET.SubElement(ET.SubElement(profile, 'build'), 'plugins'), 'plugin')
        ET.SubElement(plugin, 'artifactId').text = 'maven-failsafe-plugin'
        config = ET.SubElement(plugin, 'configuration')
        ET.SubElement(config, 'failIfNoTests').text = 'true'
        if definition['includes']:
            includes = ET.SubElement(config, 'includes')
            for pattern in definition['includes']:
                ET.SubElement(includes, 'include').text = pattern
        goals = ET.SubElement(ET.SubElement(ET.SubElement(plugin, 'executions'), 'execution'), 'goals')
        ET.SubElement(goals, 'goal').text = 'integration-test'
        ET.SubElement(goals, 'goal').text = 'verify'
        for name in definition['classes']:
            source = root / 'backend/src/test/java' / (name.replace('.', '/') + '.java')
            source.parent.mkdir(parents=True, exist_ok=True)
            source.write_text('// Synthetic inventory fixture; never compiled or counted as DB evidence.\n')
    for name in selected['migrations']:
        source = root / 'backend/src/main/resources/db/migration' / name
        source.parent.mkdir(parents=True, exist_ok=True)
        source.write_text('-- synthetic inventory fixture only\n')
    (root / 'backend/pom.xml').write_bytes(ET.tostring(pom))


class InventoryTests(unittest.TestCase):
    def test_exact_foundation_selects_only_approved_two_checks(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary); fixture(root, 'foundation-v1')
            value = ci.inventory(root)
            self.assertEqual(['postgres-it'], value['profiles'])
            self.assertEqual(2, value['expected'])

    def test_exact_combined_selects_all_seven_profiles_and_118_checks(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary); fixture(root, 'combined-v1-v6')
            value = ci.inventory(root)
            self.assertEqual(7, len(value['profiles'])); self.assertEqual(118, value['expected'])
            self.assertEqual(12, sum(len(item['databases']) for item in value['definitions'].values()))

    def test_released_runtime_snapshot_has_eight_profiles_and_126_checks(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary); fixture(root, 'combined-runtime-v1-v6')
            value = ci.inventory(root)
            self.assertEqual(8, len(value['profiles'])); self.assertEqual(126, value['expected'])
            self.assertEqual(14, sum(len(item['databases']) for item in value['definitions'].values()))

    def test_grade_v7_requires_nine_profiles_and_all_150_cases(self):
        with tempfile.TemporaryDirectory() as temporary:
            root=Path(temporary);fixture(root,'combined-grade-v1-v7');value=ci.inventory(root)
            self.assertEqual(150,value['expected']);self.assertEqual(9,len(value['profiles']))
            self.assertEqual(24,value['definitions']['grade-persistence-it']['expected'])
            tree=ci.read_xml(root/'backend/pom.xml');profiles=tree.find('m:profiles',ci.NS);profiles.remove(profiles[-1]);tree_path=root/'backend/pom.xml';tree_path.write_bytes(ET.tostring(tree))
            with self.assertRaises(ValueError):ci.inventory(root)

    def test_migration_lease_v7_requires_ten_profiles_and_all_161_cases(self):
        with tempfile.TemporaryDirectory() as temporary:
            root=Path(temporary);fixture(root,'combined-grade-lease-v1-v7');value=ci.inventory(root)
            self.assertEqual(161,value['expected']);self.assertEqual(10,len(value['profiles']))
            self.assertEqual(11,value['definitions']['migration-lease-persistence-it']['expected'])

    def test_partial_profiles_or_migrations_fail_without_fallback(self):
        for mutation in ('profile', 'migration', 'class', 'repeatable-migration'):
            with self.subTest(mutation=mutation), tempfile.TemporaryDirectory() as temporary:
                root = Path(temporary); fixture(root, 'combined-v1-v6')
                if mutation == 'profile':
                    p = root / 'backend/pom.xml'; tree = ci.read_xml(p)
                    profiles = tree.find('m:profiles', ci.NS); profiles.remove(profiles[-1]); p.write_bytes(ET.tostring(tree))
                elif mutation == 'migration':
                    next((root / 'backend/src/main/resources/db/migration').glob('V6__*')).unlink()
                elif mutation == 'class':
                    next((root / 'backend/src/test/java').rglob('EnrollmentHttpPersistenceCheck.java')).unlink()
                else:
                    (root / 'backend/src/main/resources/db/migration/R__unapproved.sql').write_text('-- unexpected migration')
                with self.assertRaises(ValueError): ci.inventory(root)

    def test_fail_closed_for_omitted_verify_or_unsafe_failsafe_flags(self):
        for mutation in ('verify', 'no-tests', 'skip', 'skipTests', 'skipITs', 'testFailureIgnore', 'includes'):
            with self.subTest(mutation=mutation), tempfile.TemporaryDirectory() as temporary:
                root = Path(temporary); fixture(root, 'foundation-v1')
                path = root / 'backend/pom.xml'; tree = ci.read_xml(path)
                plugin = tree.find('.//m:plugin', ci.NS); config = plugin.find('m:configuration', ci.NS)
                if mutation == 'verify':
                    goals = plugin.find('.//m:goals', ci.NS); goals.remove(goals[-1])
                elif mutation == 'no-tests': config.find('m:failIfNoTests', ci.NS).text = 'false'
                elif mutation == 'includes':
                    ET.SubElement(ET.SubElement(config, '{' + ci.NS['m'] + '}includes'), '{' + ci.NS['m'] + '}include').text = '**/Unapproved.java'
                else: ET.SubElement(config, '{' + ci.NS['m'] + '}' + mutation).text = 'true'
                path.write_bytes(ET.tostring(tree))
                with self.assertRaises(ValueError): ci.inventory(root)

    def test_duplicate_or_unknown_failsafe_profile_fails(self):
        for rename in (False, True):
            with self.subTest(rename=rename), tempfile.TemporaryDirectory() as temporary:
                root = Path(temporary); fixture(root, 'foundation-v1')
                path = root / 'backend/pom.xml'; tree = ci.read_xml(path); profiles = tree.find('m:profiles', ci.NS)
                duplicate = copy.deepcopy(profiles[0])
                if rename: duplicate.find('m:id', ci.NS).text = 'unknown-it'
                profiles.append(duplicate); path.write_bytes(ET.tostring(tree))
                with self.assertRaises(ValueError): ci.inventory(root)

    def test_combined_source_cannot_masquerade_as_foundation(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary); fixture(root, 'foundation-v1')
            path = root / 'backend/src/test/java/com/example/sis/auth/AuthenticationPersistenceCheck.java'
            path.parent.mkdir(parents=True); path.write_text('// omitted profile must fail')
            with self.assertRaises(ValueError): ci.inventory(root)

    def test_inconsistent_contract_counts_or_database_mapping_fails(self):
        for mutation in ('count', 'mapping', 'zero'):
            with self.subTest(mutation=mutation), tempfile.TemporaryDirectory() as temporary:
                root = Path(temporary); fixture(root, 'foundation-v1'); contract = copy.deepcopy(CONTRACT)
                definition = contract['profiles']['postgres-it']
                if mutation == 'count': definition['expected'] = 99
                elif mutation == 'mapping': definition['url_variables'] = []
                else: definition['classes'][FOUNDATION] = 0
                path = root / 'contract.json'; path.write_text(json.dumps(contract))
                with self.assertRaises(ValueError): ci.inventory(root, path)

    def test_demo_admin_snapshot_requires_nine_profiles_and_all_150_checks(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary); fixture(root, 'combined-demo-admin-v1-v6')
            value = ci.inventory(root)
            self.assertEqual(9, len(value['profiles'])); self.assertEqual(150, value['expected'])
            self.assertEqual(24, value['definitions'][DEMO]['expected'])
            source = next((root / 'backend/src/test/java').rglob('DemoAdminPersistenceCheck.java')); source.unlink()
            with self.assertRaises(ValueError): ci.inventory(root)


    def test_demo_admin_source_without_its_profile_fails(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary); fixture(root, 'combined-demo-admin-v1-v6')
            path = root / 'backend/pom.xml'; tree = ci.read_xml(path)
            profiles = tree.find('m:profiles', ci.NS); profiles.remove(profiles[-1]); path.write_bytes(ET.tostring(tree))
            with self.assertRaisesRegex(ValueError, 'outside the declared profile inventory'): ci.inventory(root)


    def test_suite_owned_databases_need_a_safe_prefix_and_no_runner_databases(self):
        for change in ({'suite_database_prefix': 'postgres'}, {'suite_database_prefix': ''}, {'suite_database_prefix': "sis_x';_"},
                       {'databases': ['sis_demo_admin_'], 'url_variables': ['']}, {'suite_database_prefix': None}):
            with self.subTest(change=change), tempfile.TemporaryDirectory() as temporary:
                root = Path(temporary); fixture(root, 'combined-demo-admin-v1-v6'); contract = copy.deepcopy(CONTRACT)
                contract['profiles'][DEMO].update(change)
                path = root / 'contract.json'; path.write_text(json.dumps(contract))
                with self.assertRaises(ValueError): ci.inventory(root, path)




    def test_current_combination_preserves_historical_counts_and_explicit_overrides(self):
        with tempfile.TemporaryDirectory() as temporary:
            root=Path(temporary);fixture(root,'combined-s404-e6-v1-v7');value=ci.inventory(root)
            self.assertEqual(11,len(value['profiles']));self.assertEqual(195,value['expected'])
            self.assertEqual(26,value['definitions'][DEMO]['expected']);self.assertEqual(9,value['definitions']['runtime-persistence-it']['expected'])
            self.assertEqual(126,CONTRACT['snapshots']['combined-runtime-v1-v6']['expected'])
            self.assertEqual(24,CONTRACT['profiles'][DEMO]['expected']);self.assertEqual(8,CONTRACT['profiles']['runtime-persistence-it']['expected'])
    def test_account_boundary_adds_one_profile_with_nine_cases(self):
        with tempfile.TemporaryDirectory() as temporary:
            root=Path(temporary);fixture(root,'combined-s404-accounts-v1-v7');value=ci.inventory(root)
            self.assertEqual(12,len(value['profiles']));self.assertEqual(205,value['expected'])
            self.assertEqual(10,value['definitions']['database-accounts-persistence-it']['expected'])
            self.assertEqual(2,len(value['definitions']['database-accounts-persistence-it']['databases']))
    def test_original_historical_inventory_bytes_remain_bound_to_source_shas(self):
        for entry in CONTRACT['historical_sources'].values():
            raw=(SCRIPTS/entry['inventory_file']).read_bytes()
            self.assertEqual(entry['inventory_sha256'],ci.hashlib.sha256(raw).hexdigest())
            self.assertRegex(entry['sha'],r'^[0-9a-f]{40}$')
    def test_snapshot_override_cannot_change_execution_or_skipping_rules(self):
        contract=copy.deepcopy(CONTRACT);contract['snapshots']['combined-s404-e6-v1-v7']['profile_overrides']['runtime-persistence-it']['skip']=True
        with self.assertRaises(ValueError):ci.snapshot_definitions(contract,'combined-s404-e6-v1-v7')

class ReportTests(unittest.TestCase):
    def test_equal_count_with_substituted_testcase_identity_fails(self):
        with tempfile.TemporaryDirectory() as temporary:
            folder=Path(temporary);report(folder)
            expected={FOUNDATION:['case[0]','case[1]']}
            self.assertEqual(2,ci.verify_reports(folder,{FOUNDATION:2},expected_cases=expected)['tests'])
            expected[FOUNDATION][1]='different-source-test'
            with self.assertRaisesRegex(ValueError,'identities'):ci.verify_reports(folder,{FOUNDATION:2},expected_cases=expected)
    def test_positive_fixtures_for_every_complete_profile(self):
        for profile, definition in CONTRACT['profiles'].items():
            with self.subTest(profile=profile), tempfile.TemporaryDirectory() as temporary:
                folder = Path(temporary)
                for name, count in definition['classes'].items(): report(folder, name, count)
                result = ci.verify_reports(folder, definition['classes'])
                self.assertEqual(definition['expected'], result['tests'])

    def test_missing_empty_and_malformed_reports_fail(self):
        for content in (None, '', '<testsuite'):
            with self.subTest(content=content), tempfile.TemporaryDirectory() as temporary:
                folder = Path(temporary)
                if content is not None: (folder / 'TEST-bad.xml').write_text(content)
                with self.assertRaises((ValueError, ET.ParseError)): ci.verify_reports(folder, {FOUNDATION: 2})

    def test_declared_failure_error_skip_zero_and_wrong_counts_fail(self):
        for key, value in [('failures', '1'), ('errors', '1'), ('skipped', '1'), ('tests', '0'), ('tests', '1'), ('tests', '3'), ('tests', '-1'), ('tests', 'invalid')]:
            with self.subTest(key=key, value=value), tempfile.TemporaryDirectory() as temporary:
                folder = Path(temporary); path = report(folder); tree = ci.read_xml(path); tree.set(key, value); path.write_bytes(ET.tostring(tree))
                with self.assertRaises(ValueError): ci.verify_reports(folder, {FOUNDATION: 2})

    def test_hidden_failed_errored_or_skipped_testcases_fail(self):
        for tag in ('failure', 'error', 'skipped', 'flakyFailure', 'flakyError'):
            with self.subTest(tag=tag), tempfile.TemporaryDirectory() as temporary:
                folder = Path(temporary); path = report(folder); tree = ci.read_xml(path); ET.SubElement(tree[0], tag); path.write_bytes(ET.tostring(tree))
                with self.assertRaises(ValueError): ci.verify_reports(folder, {FOUNDATION: 2})

    def test_foreign_duplicate_and_missing_suite_or_testcase_identity_fail(self):
        for mutation in ('foreign-suite', 'duplicate-suite', 'missing-suite', 'foreign-case', 'duplicate-case', 'missing-name', 'missing-case'):
            with self.subTest(mutation=mutation), tempfile.TemporaryDirectory() as temporary:
                folder = Path(temporary); path = report(folder); tree = ci.read_xml(path); expected = {FOUNDATION: 2}
                if mutation == 'foreign-suite': tree.set('name', 'unknown.Test')
                elif mutation == 'duplicate-suite': report(folder, filename='TEST-duplicate.xml')
                elif mutation == 'missing-suite': expected['missing.Test'] = 1
                elif mutation == 'foreign-case': tree[0].set('classname', 'other.Test')
                elif mutation == 'duplicate-case': tree[1].set('name', tree[0].get('name'))
                elif mutation == 'missing-name': tree[0].attrib.pop('name')
                else: tree.remove(tree[-1])
                path.write_bytes(ET.tostring(tree))
                with self.assertRaises(ValueError): ci.verify_reports(folder, expected)

    def test_stale_and_entity_reports_fail(self):
        with tempfile.TemporaryDirectory() as temporary:
            folder = Path(temporary); path = report(folder)
            with self.assertRaisesRegex(ValueError, 'Stale'): ci.verify_reports(folder, {FOUNDATION: 2}, path.stat().st_mtime + 1)
            path.write_text('<!DOCTYPE testsuite [<!ENTITY x "unsafe">]><testsuite/>')
            with self.assertRaisesRegex(ValueError, 'DTD'): ci.verify_reports(folder, {FOUNDATION: 2})


class OrchestrationTests(unittest.TestCase):
    def test_bounded_authenticated_sql_readiness_and_version_failure(self):
        clock = [0.0]; calls = []
        def sql(query, timeout):
            calls.append((query, timeout))
            if len(calls) == 1: raise ci.subprocess.TimeoutExpired('psql', timeout)
            return '18.7|f|UTF8\n'
        ci.wait_ready(sql, timeout=3, monotonic=lambda: clock[0], sleep=lambda n: clock.__setitem__(0, clock[0] + n))
        self.assertEqual(2, len(calls)); self.assertTrue(all(n <= 3 for query, n in calls))
        for response in ('18.6|f|UTF8', '18.7|t|UTF8', '18.7|f|LATIN1'):
            clock[0] = 0
            with self.subTest(response=response), self.assertRaisesRegex(RuntimeError, 'timed out'):
                ci.wait_ready(lambda *a, **k: response, timeout=2, monotonic=lambda: clock[0], sleep=lambda n: clock.__setitem__(0, clock[0] + n))
            self.assertLessEqual(clock[0], 2)

    def test_aggregate_requires_all_four_success_and_rejects_missing_cancelled_skipped_failure(self):
        complete = dict.fromkeys(('backend', 'frontend', 'inventory', 'postgres'), 'success')
        ci.require_results(complete)
        for key in complete:
            for state in ('failure', 'cancelled', 'skipped', None):
                values = complete.copy(); values[key] = state
                with self.subTest(job=key, state=state), self.assertRaises(ValueError): ci.require_results(values)
        with self.assertRaises(ValueError): ci.require_results({'backend': 'success', 'frontend': 'success'})

    def run_case(self, mode):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary); out = root / 'evidence'; out.mkdir(); (root / 'backend').mkdir(); commands = []
            env = dict(PGHOST='127.0.0.1', PGPORT='5432', PGDATABASE='postgres', PGUSER='synthetic_ci_user', PGPASSWORD='dummy-private-password')
            def execute(command, **kwargs):
                commands.append(command); output = ''; error = ''; code = 0
                if command[0] == 'psql' and 'server_version' in command[-1]: output = '18.7|f|UTF8\n'
                if command[0] == 'psql' and 'pg_control_system' in command[-1]: output = '70000' + kwargs['env']['PGPORT'] + '\n'
                if command[0] == 'java': error = 'openjdk version "21.0.1"'
                if command[0] == 'bash' and 'clean' in command:
                    if mode != 'missing':
                        path = report(root / 'backend/target/failsafe-reports', count=1 if mode == 'count' else 2)
                        if mode == 'skip':
                            tree = ci.read_xml(path); tree.set('skipped', '1'); ET.SubElement(tree[0], 'skipped'); path.write_bytes(ET.tostring(tree))
                        # Fixture writes complete within one Windows timestamp tick; mark this mock run's report fresh.
                        os.utime(path, (time.time() + 1, time.time() + 1))
                    if mode == 'maven-failure': code = 1
                    output = 'build diagnostics dummy-private-password'
                return types.SimpleNamespace(returncode=code, stdout=output, stderr=error)
            with patch.object(ci.subprocess, 'run', side_effect=execute):
                code = ci.execute(root, 'postgres-it', CONTRACT['profiles']['postgres-it'], out, env)
            result = json.loads((out / 'result.json').read_text())
            for path in out.iterdir(): self.assertNotIn('dummy-private-password', path.read_text())
            self.assertFalse(any('DROP ' in ' '.join(command) or 'DELETE ' in ' '.join(command) for command in commands))
            return code, result

    def test_successful_maven_and_exact_reports_produce_pass_and_redacted_evidence(self):
        code, result = self.run_case('success'); self.assertEqual(0, code); self.assertEqual('PASS', result['status'])

    def test_maven_failure_missing_reports_skip_and_count_mismatch_produce_nonzero(self):
        for mode in ('maven-failure', 'missing', 'skip', 'count'):
            with self.subTest(mode=mode):
                code, result = self.run_case(mode); self.assertEqual(1, code); self.assertEqual('FAIL', result['status'])
                self.assertIn({'maven-failure': 'Maven build', 'missing': 'missing', 'skip': 'skipped', 'count': 'count'}[mode], result['error'])

    def test_http_and_runtime_profiles_receive_fresh_private_key_and_retain_separate_health_reports(self):
        for profile in ('http-persistence-it', 'runtime-persistence-it', 'grade-persistence-it'):
            with self.subTest(profile=profile), tempfile.TemporaryDirectory() as temporary:
                root = Path(temporary); out = root / 'evidence'; out.mkdir(); (root / 'backend').mkdir()
                env = dict(PGHOST='127.0.0.1', PGPORT='5432', SIS_CI_POSTGRES_PORTS='5432,5433,5434', PGDATABASE='postgres', PGUSER='dummy_user', PGPASSWORD='dummy_password')
                definition = CONTRACT['profiles'][profile]; keys = []
                def execute(command, **kwargs):
                    output = ''; error = ''
                    if command[0] == 'psql' and 'server_version' in command[-1]: output = '18.7|f|UTF8\n'
                    if command[0] == 'psql' and 'pg_control_system' in command[-1]: output = '70000' + kwargs['env']['PGPORT'] + '\n'
                    if command[0] == 'java': error = 'openjdk version "21.0.1"'
                    if command[0] == 'bash' and 'clean' in command:
                        key = kwargs['env'].get('SIS_AUTH_JWT_SECRET_BASE64')
                        self.assertTrue(key); self.assertEqual(32, len(ci.base64.b64decode(key, validate=True))); keys.append(key)
                        for name, count in definition['classes'].items():
                            path = report(root / 'backend/target/failsafe-reports', name, count)
                            os.utime(path, (time.time() + 1, time.time() + 1))
                        for folder in ('http-contract-reports', 'http-contract-guard-reports'):
                            report(root / 'backend/target' / folder, 'separate.health.fixture', 1)
                        output = key
                    return types.SimpleNamespace(returncode=0, stdout=output, stderr=error)
                with patch.object(ci.subprocess, 'run', side_effect=execute):
                    self.assertEqual(0, ci.execute(root, profile, definition, out, env))
                self.assertEqual(1, len(keys))
                for path in out.iterdir(): self.assertNotIn(keys[0], path.read_text())
                for folder in ('http-contract-reports', 'http-contract-guard-reports'):
                    self.assertTrue(list(out.glob(folder + '-TEST-*.xml')))

    def test_a_declared_database_without_any_kept_history_is_not_reported_as_removed(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary); out = root / 'evidence'; out.mkdir(); (root / 'backend').mkdir()
            env = dict(PGHOST='127.0.0.1', PGPORT='5432', SIS_CI_POSTGRES_PORTS='5432,5433', PGDATABASE='postgres', PGUSER='dummy_user', PGPASSWORD='dummy_password')
            definition = CONTRACT['profiles']['database-accounts-persistence-it']
            def execute(command, **kwargs):
                output = ''; error = ''; code = 0
                if command[0] == 'psql' and 'server_version' in command[-1]: output = '18.7|f|UTF8\n'
                if command[0] == 'psql' and 'pg_control_system' in command[-1]: output = '70000' + kwargs['env']['PGPORT'] + '\n'
                if command[0] == 'psql' and 'flyway_schema_history' in command[-1]: code = 2; error = 'database does not exist'
                if command[0] == 'java': error = 'openjdk version "21.0.1"'
                if command[0] == 'bash' and 'clean' in command:
                    path = report(root / 'backend/target/failsafe-reports', next(iter(definition['classes'])), definition['expected'])
                    os.utime(path, (time.time() + 1, time.time() + 1))
                return types.SimpleNamespace(returncode=code, stdout=output, stderr=error)
            with patch.object(ci.subprocess, 'run', side_effect=execute):
                self.assertEqual(1, ci.execute(root, 'database-accounts-persistence-it', definition, out, env))
            self.assertEqual([], json.loads((out / 'database-inventory.json').read_text())['removed_by_this_run'])

    def test_every_run_gets_both_logins_and_flyway_never_uses_the_superuser(self):
        declared = lambda env: env['SIS_TEST_DATABASES'].split(',')
        for failing in (False, True):
            with self.subTest(failing=failing), tempfile.TemporaryDirectory() as temporary:
                root = Path(temporary); out = root / 'evidence'; out.mkdir(); (root / 'backend').mkdir(); setups = []; builds = []; reads = []
                env = dict(PGHOST='127.0.0.1', PGPORT='5432', SIS_CI_POSTGRES_PORTS='5432,5433,5434', PGDATABASE='postgres', PGUSER='dummy_user', PGPASSWORD='dummy_password')
                definition = CONTRACT['profiles']['database-accounts-persistence-it']; guard = 'sis_accounts_guard_' + '0' * 32
                def execute(command, **kwargs):
                    output = ''; error = ''; code = 0
                    if command[0] == 'psql' and 'server_version' in command[-1]: output = '18.7|f|UTF8\n'
                    if command[0] == 'psql' and 'pg_control_system' in command[-1]: output = '70000' + kwargs['env']['PGPORT'] + '\n'
                    if command[0] == 'psql' and ('CREATE DATABASE' in command[-1] or 'COMMENT ON DATABASE' in command[-1] or 'flyway_schema_history' in command[-1]):
                        reads.append((kwargs['env']['PGPORT'], kwargs['env']['PGDATABASE'], command[-1].split(' order by ')[0].split(' ENCODING ')[0]))
                    if command[0] == 'psql' and command[-1].startswith('select oid from pg_database'): output = '16384\n'
                    if command[0] == 'psql' and command[-1].startswith('select datname from pg_database'):
                        output = 'postgres\ntemplate0\ntemplate1\n' + (declared(kwargs['env'])[0] + '\n' if builds and kwargs['env']['PGPORT'] == '5432' else '')
                    if command[0] == 'psql' and command[-1] == '-':
                        setups.append((command, kwargs))
                        if failing: code = 3; error = 'refused ' + kwargs['env']['SIS_MIGRATION_PASSWORD']
                    if command[0] == 'java': error = 'openjdk version "21.0.1"'
                    if command[0] == 'bash' and 'clean' in command:
                        builds.append(kwargs['env'])
                        history = root / 'backend/target/database-history'; history.mkdir(parents=True)
                        (history / (declared(kwargs['env'])[1] + '.log')).write_text('1|V1__technical_baseline.sql|1|t\n')
                        (history / (guard + '.log')).write_text('')
                        path = report(root / 'backend/target/failsafe-reports', next(iter(definition['classes'])), definition['expected'])
                        os.utime(path, (time.time() + 1, time.time() + 1))
                    return types.SimpleNamespace(returncode=code, stdout=output, stderr=error)
                with patch.object(ci.subprocess, 'run', side_effect=execute):
                    self.assertEqual(1 if failing else 0, ci.execute(root, 'database-accounts-persistence-it', definition, out, env))
                secrets = {setups[0][1]['env'][name] for name in ('SIS_APP_RUNTIME_PASSWORD', 'SIS_MIGRATION_PASSWORD')}
                self.assertEqual(2, len(secrets))
                for path in out.iterdir():
                    for secret in secrets: self.assertNotIn(secret, path.read_text())
                if failing:
                    self.assertEqual([], builds); self.assertEqual(4, len(reads)); continue
                # Every declared database has a cluster of its own and the mark of this run. The history of a removed one comes from the file that the suite kept.
                first, second = declared(builds[0]); run = builds[0]['SIS_TEST_RUN_ID']; self.assertRegex(run, '^[0-9a-f]{32}$')
                self.assertEqual([('5432', 'postgres', 'CREATE DATABASE ' + first), ('5432', 'postgres', 'COMMENT ON DATABASE ' + first + " IS 'sis-test-run " + run + " 700005432 16384'"),
                                  ('5433', 'postgres', 'CREATE DATABASE ' + second), ('5433', 'postgres', 'COMMENT ON DATABASE ' + second + " IS 'sis-test-run " + run + " 700005433 16384'"),
                                  ('5432', first, 'select version,script,checksum,success from flyway_schema_history')], reads)
                self.assertEqual('5432=700005432,5433=700005433', builds[0]['SIS_TEST_CLUSTERS'])
                self.assertEqual({'databases': [first, second], 'server_ports': {first: '5432', second: '5433'}, 'clusters': {'5432': '700005432', '5433': '700005433'},
                                  'removed_by_this_run': sorted([second, guard])}, json.loads((out / 'database-inventory.json').read_text()))
                self.assertEqual('1|V1__technical_baseline.sql|1|t\n', (out / (second + '-migrations.log')).read_text())
                self.assertEqual(['jdbc:postgresql://127.0.0.1:5432/' + first, 'jdbc:postgresql://127.0.0.1:5433/' + second], [builds[0][name] for name in ('SIS_ACCOUNTS_URL', 'SIS_ACCOUNTS_DENIED_URL')])
                self.assertEqual([ci.ACCOUNTS.read_text(encoding='utf-8')] * 2, [item[1]['input'] for item in setups])
                self.assertEqual([('5432', first), ('5433', second)], [(item[1]['env']['PGPORT'], item[1]['env']['PGDATABASE']) for item in setups])
                self.assertEqual(['sis_accounts_', 'sis_accounts_denied_'], [name[:-12] for name in (first, second)])
                for command, _ in setups: self.assertFalse(secrets & set(' '.join(command).split()))
                self.assertEqual(('dummy_user', 'sis_s404_migrator', 'SET ROLE sis_s404_schema_owner'),
                                 tuple(builds[0][name] for name in ('SPRING_DATASOURCE_USERNAME', 'SPRING_FLYWAY_USER', 'SPRING_FLYWAY_INITSQLS_0')))
                self.assertEqual(secrets, {builds[0]['SPRING_FLYWAY_PASSWORD'], builds[0]['SIS_APP_RUNTIME_PASSWORD']})
                self.assertTrue(builds[0]['SIS_AUTH_JWT_SECRET_BASE64'])

    def test_a_used_shared_or_missing_cluster_stops_the_run_before_anything_is_changed(self):
        definition = CONTRACT['profiles']['http-persistence-it']; self.assertEqual(3, len(definition['databases']))
        for mode, ports, message in (('too-few', '5432,5433', 'needs its own disposable server'), ('not-first', '5433,5432,5434', 'PGPORT first'), ('twice', '5432,5433,5433', 'different valid ports'),
                                     ('used', '5432,5433,5434', 'Port 5434 already has: production_copy'), ('shared', '5432,5433,5434', 'cluster of its own'), ('no-identity', '5432,5433,5434', 'cluster of its own')):
            with self.subTest(mode=mode), tempfile.TemporaryDirectory() as temporary:
                root = Path(temporary); out = root / 'evidence'; out.mkdir(); (root / 'backend').mkdir(); commands = []
                env = dict(PGHOST='127.0.0.1', PGPORT='5432', SIS_CI_POSTGRES_PORTS=ports, PGDATABASE='postgres', PGUSER='dummy_user', PGPASSWORD='dummy_password')
                def execute(command, **kwargs):
                    output = ''; port = kwargs['env']['PGPORT']; commands.append(command[-1])
                    if 'server_version' in command[-1]: output = '18.7|f|UTF8\n'
                    if 'pg_control_system' in command[-1]: output = {'shared': '7000\n', 'no-identity': '\n'}.get(mode, '7000' + port + '\n')
                    if 'pg_database' in command[-1]: output = 'postgres\ntemplate0\ntemplate1\n' + ('production_copy\n' if mode == 'used' and port == '5434' else '')
                    return types.SimpleNamespace(returncode=0, stdout=output, stderr='')
                with patch.object(ci.subprocess, 'run', side_effect=execute):
                    self.assertEqual(1, ci.execute(root, 'http-persistence-it', definition, out, env))
                self.assertIn(message, json.loads((out / 'result.json').read_text())['error'])
                self.assertTrue(all(command.startswith(('select ', 'SELECT ')) for command in commands), commands)

    def test_tokens_keys_and_credentials_are_removed_from_diagnostics(self):
        token = '.'.join(('eyJhbGciOiJIUzI1NiJ9', 'eyJhIjoxfQ', 'c2ln'))
        value = ci.sanitize('secret-password secret-signing-key ' + token, ['secret-password', 'secret-signing-key'], Path('/source'))
        for secret in ('secret-password', 'secret-signing-key', token): self.assertNotIn(secret, value)

    def test_demo_admin_profile_needs_a_fresh_server_and_one_database_per_case(self):
        definition = CONTRACT['profiles'][DEMO]
        for mode, before, after, expected in (('success', 0, 24, 0), ('used-server', 1, 24, 1), ('foreign', 0, 24, 1), ('missing', 0, 23, 1), ('extra', 0, 25, 1)):
            with self.subTest(mode=mode), tempfile.TemporaryDirectory() as temporary:
                root = Path(temporary); out = root / 'evidence'; out.mkdir(); (root / 'backend').mkdir()
                env = dict(PGHOST='127.0.0.1', PGPORT='5432', PGDATABASE='postgres', PGUSER='dummy_user',
                           PGPASSWORD='dummy_password', SPRING_DATASOURCE_URL='jdbc:postgresql://other/unrelated')
                maven = []
                def execute(command, **kwargs):
                    output = ''; error = ''
                    if command[0] == 'psql' and 'server_version' in command[-1]: output = '18.7|f|UTF8\n'
                    if command[0] == 'psql' and 'pg_control_system' in command[-1]: output = '70000' + kwargs['env']['PGPORT'] + '\n'
                    if command[0] == 'psql' and 'pg_database' in command[-1]:
                        count = after if maven else before
                        output = 'postgres\n' + ('sis_demo_admin_foreign\n' if maven or mode == 'foreign' else '') + ''.join('sis_demo_admin_%032x\n' % n for n in range(count))
                    if command[0] == 'java': error = 'openjdk version "21.0.1"'
                    if command[0] == 'bash' and 'clean' in command:
                        maven.append(dict(kwargs['env']))
                        for name, count in definition['classes'].items():
                            path = report(root / 'backend/target/failsafe-reports', name, count)
                            os.utime(path, (time.time() + 1, time.time() + 1))
                    return types.SimpleNamespace(returncode=0, stdout=output, stderr=error)
                with patch.object(ci.subprocess, 'run', side_effect=execute):
                    self.assertEqual(expected, ci.execute(root, DEMO, definition, out, env))
                self.assertEqual(0 if mode in ('used-server', 'foreign') else 1, len(maven))
                for given in maven:
                    self.assertEqual('jdbc:postgresql://127.0.0.1:5432', given['SIS_DEMO_TEST_SERVER'])
                    self.assertEqual(('yes', 'dummy_user', 'dummy_password'),
                                     tuple(given['SIS_DEMO_TEST_' + key] for key in ('DISPOSABLE', 'USER', 'PASSWORD')))
                    self.assertNotIn('SPRING_DATASOURCE_URL', given)
                self.assertEqual(24 if mode == 'success' else 0, len(list(out.glob('*-migrations.log'))))




if __name__ == '__main__':
    unittest.main(verbosity=2)
