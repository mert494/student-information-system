"""Issue #64: the last step of the hosted Playwright pilot must fail closed. Synthetic files only."""
import io
import json
import os
from pathlib import Path
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from hosted_e2e_evidence import REQUIRED_CASE, collect, redact

SHA, KEY = 'a' * 40, 'gha-1-1'
OTHERS = [f'Grade case {number}' for number in range(1, 6)]
VERIFIER = '''import argparse, json, pathlib
p = argparse.ArgumentParser()
for n in ('suite', 'directory', 'run-id', 'invocation-id', 'expected-head'): p.add_argument('--' + n)
a = p.parse_args(); run = json.loads((pathlib.Path(a.directory) / 'run.json').read_text())
ok = (run['invocationId'], run['headSha']) == (a.invocation_id, a.expected_head) and a.run_id.endswith({'anonymous': '-anon', 'grade': '-grade'}[a.suite])
print('verified' if ok else 'rejected'); raise SystemExit(not ok)
'''


class HostedEvidenceTests(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        self.source, self.output = self.root / 'source', self.root / 'evidence'
        (self.source / 'scripts').mkdir(parents=True)
        (self.source / 'scripts/verify_playwright_evidence.py').write_text(VERIFIER, encoding='utf-8')
        self.cases([*OTHERS, REQUIRED_CASE])
        self.cases(['login redirect', 'unknown account'], 'playwright_product_inventory.json')
        for suffix, failed in (('pass', 0), ('fail', 1)):
            self.report(suffix, failed)
        for suffix in ('anon', 'grade'):
            directory = self.source / '_local/product-e2e' / f'{KEY}-{suffix}'
            directory.mkdir(parents=True)
            (directory / 'run.json').write_text(json.dumps(
                {'invocationId': 'x-' + suffix, 'headSha': SHA, 'containerId': 'c' * 64, 'backendURL': 'http://127.0.0.1:43337'}), encoding='utf-8')
            for name in ('backend.log', 'frontend.log', 'results.json', 'execution.json'):
                (directory / name).write_text('{}\n', encoding='utf-8')
        (directory / 'inactive-proof.json').write_text('{}', encoding='utf-8')  # the last directory is the Grade one

    def cases(self, titles, file='grade_product_inventory.json'):
        (self.source / 'scripts' / file).write_text(json.dumps({'cases': titles}), encoding='utf-8')

    def report(self, suffix, failed):
        directory = self.source / '_local/s4-06' / f'{KEY}-{suffix}'
        directory.mkdir(parents=True, exist_ok=True)
        (directory / 'results.json').write_text(json.dumps(
            {'stats': {'expected': 1 - failed, 'unexpected': failed, 'flaky': 0, 'skipped': 0}}), encoding='utf-8')
        (directory / 'junit.xml').write_text(
            f'<testsuites><testsuite><testcase name="t">{"<failure/>" * failed}</testcase></testsuite></testsuites>', encoding='utf-8')

    def run_collect(self, sha=SHA):
        rows, safe = collect(self.source, sha, KEY, self.output)
        return {name: passed for name, passed, _ in rows}, safe, rows

    def test_complete_run_passes_and_publishes_no_runtime_details(self):
        extra = self.source / '_local/product-e2e' / f'{KEY}-grade/test-results'
        extra.mkdir()
        (extra / 'error-context.md').write_text('page', encoding='utf-8')
        result, safe, _ = self.run_collect()
        self.assertTrue(safe and all(result.values()), result)
        self.assertEqual({'SHA256SUMS', 'synthetic', 'negative-control', 'anonymous', 'grade'}, set(os.listdir(self.output)))
        self.assertEqual({'run-facts.json', 'execution.json', 'inactive-proof.json'}, set(os.listdir(self.output / 'grade')))
        self.assertEqual({'headSha': SHA}, json.loads((self.output / 'grade/run-facts.json').read_text(encoding='utf-8')))
        self.assertEqual({'junit.xml'}, set(os.listdir(self.output / 'synthetic')))
        self.assertEqual(7, len((self.output / 'SHA256SUMS').read_text(encoding='utf-8').splitlines()))

    def test_evidence_of_another_commit_is_rejected(self):
        result, _, _ = self.run_collect('b' * 40)
        self.assertEqual((False, False, True), (result['anonymous'], result['grade'], result['synthetic']))

    def test_missing_suite_fails_but_the_rest_is_kept(self):
        for file in (self.source / '_local/product-e2e' / f'{KEY}-grade').iterdir():
            file.unlink()
        result, safe, _ = self.run_collect()
        self.assertEqual((False, True, True), (result['grade'], result['anonymous'], safe))

    def test_grade_run_without_the_inactive_offering_case_is_rejected(self):
        for number, last in enumerate(('ADMIN Grade denial', 'INACTIVE CourseOffering: one mutation returns 403')):
            with self.subTest(last=last):
                self.cases([*OTHERS, last])
                self.output = self.root / f'evidence-{number}'
                result, safe, rows = self.run_collect()
                self.assertEqual((False, True, True), (result['grade'], result['anonymous'], safe))
                self.assertIn('the required INACTIVE CourseOffering case is not one of them', str(rows))

    def test_source_with_a_missing_repeated_or_extra_case_is_rejected(self):
        grade, anonymous = 'grade_product_inventory.json', 'playwright_product_inventory.json'
        for number, (suite, file, titles) in enumerate((
                ('grade', grade, [*OTHERS[1:], REQUIRED_CASE]), ('grade', grade, [*OTHERS[1:], REQUIRED_CASE, REQUIRED_CASE]),
                ('grade', grade, [*OTHERS, 'another case', REQUIRED_CASE]), ('anonymous', anonymous, ['login redirect']))):
            with self.subTest(suite=suite, count=len(titles)):
                self.cases([*OTHERS, REQUIRED_CASE])
                self.cases(titles, file)
                self.output = self.root / f'evidence-{number}'
                result, _, rows = self.run_collect()
                self.assertFalse(result[suite])
                self.assertRegex(str(rows), r'cases passed, but this suite must have [26]')

    def test_inactive_case_without_its_proof_file_is_rejected(self):
        (self.source / '_local/product-e2e' / f'{KEY}-grade/inactive-proof.json').unlink()
        result, _, rows = self.run_collect()
        self.assertFalse(result['grade'])
        self.assertIn('left no proof file', str(rows))

    def test_recording_of_a_product_page_blocks_the_whole_upload(self):
        folder = self.source / '_local/product-e2e' / f'{KEY}-grade/test-results/case'
        folder.mkdir(parents=True)
        for name in ('trace.zip', 'video.webm', 'test-failed-1.png'):
            with self.subTest(name=name):
                (folder / name).write_bytes(b'synthetic')
                result, safe, rows = self.run_collect()
                self.assertFalse(safe or result['credential and recording scan'] or self.output.exists())
                self.assertIn(f'grade/{name} (recording)', str(rows))
                (folder / name).unlink()

    def test_screenshot_of_the_synthetic_failure_is_not_uploaded_and_does_not_block(self):
        (self.source / '_local/s4-06' / f'{KEY}-fail/test-failed-1.png').write_bytes(b'synthetic')
        self.assertTrue(self.run_collect()[1])
        self.assertEqual({'junit.xml'}, set(os.listdir(self.output / 'negative-control')))

    def test_typed_user_name_of_the_fixture_is_not_a_credential(self):
        log = self.source / '_local/product-e2e' / f'{KEY}-anon/junit.xml'
        log.write_text('fill("e2e-unknown-gha-51603065106-1-anon")\n', encoding='utf-8')
        self.assertTrue(self.run_collect()[1])

    def test_negative_control_that_passes_is_rejected(self):
        self.report('fail', 0)
        self.assertFalse(self.run_collect()[0]['negative-control'])

    def test_credentials_block_the_whole_upload_without_being_printed(self):
        log = self.source / '_local/product-e2e' / f'{KEY}-grade/junit.xml'
        for value in ('eyJhbGciOiJIUzI1NiJ9.c3ludGhldGljLW9ubHk.c2ln', '$argon2id$v=19$synthetic', 'Bearer synthetic-value-0123456789',
                      'password=synthetic-value-0123456789', '"accessToken": "synthetic-value-0123456789"',
                      'fill("synthetic_value-0123456789-abcd")', r'fill(\"synthetic_value-0123456789-abcd\")'):
            with self.subTest(value=value[:8]):
                log.write_text(f'line {value}\n', encoding='utf-8')
                result, safe, rows = self.run_collect()
                self.assertFalse(safe or result['credential and recording scan'] or self.output.exists())
                self.assertIn('grade/junit.xml', str(rows))
                self.assertNotIn(value, str(rows))
                target = io.BytesIO()
                redact(io.BytesIO(f'first\n{value}\nlast\n'.encode()), target)
                self.assertNotRegex(target.getvalue().decode(), r'synthetic|c2ln')
                self.assertTrue(target.getvalue().startswith(b'first\n') and target.getvalue().endswith(b'last\n'))


if __name__ == '__main__':
    unittest.main()
