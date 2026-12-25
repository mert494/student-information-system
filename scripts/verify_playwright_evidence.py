"""Fail-closed product execution evidence; no mock/synthetic artifact is product acceptance."""
import argparse
from datetime import datetime
import json
from pathlib import Path
import re
import xml.etree.ElementTree as ET

INVENTORY = Path(__file__).with_name('playwright_product_inventory.json')

def require(condition, message):
    if not condition:
        raise ValueError('Playwright evidence rejected: ' + message)

def timestamp(value):
    result = datetime.fromisoformat(value.replace('Z', '+00:00'))
    require(result.tzinfo is not None, 'timestamp timezone')
    return result.timestamp()

def verify(directory, run_id, invocation_id, head_sha, suite="anonymous"):
    directory = Path(directory)
    require(re.fullmatch(r'[a-z0-9][a-z0-9-]{0,39}', run_id), 'run ID')
    require(re.fullmatch(r'[0-9a-f]{40}', head_sha), 'source SHA')
    files = {name: directory / name for name in ['run.json', 'execution.json', 'results.json', 'junit.xml']}
    for path in files.values():
        require(path.is_file() and not path.is_symlink(), 'missing/nonregular ' + path.name)
    require(suite in ('anonymous', 'grade'), 'unknown evidence suite')
    inventory_path = INVENTORY if suite == 'anonymous' else INVENTORY.with_name('grade_product_inventory.json')
    inventory = json.loads(inventory_path.read_text(encoding='utf-8'))
    manifest = json.loads(files['run.json'].read_text(encoding='utf-8'))
    marker = json.loads(files['execution.json'].read_text(encoding='utf-8'))
    report = json.loads(files['results.json'].read_text(encoding='utf-8'))
    expected = set(inventory['cases'])
    for record in [manifest, marker]:
        require(record.get('schemaVersion') == 1, 'schema version')
        require(record.get('runId') == run_id and record.get('invocationId') == invocation_id, 'stale run/invocation')
        require(record.get('headSha') == head_sha and record.get('kind') == inventory['kind'], 'foreign source/kind')
    if suite == 'anonymous':
        require(manifest.get('preflight') == {'accountCount': 0, 'sessionCount': 0}, 'unverified anonymous fixture')
        require(manifest.get('postflight') == {'accountCount': 0, 'sessionCount': 0}, 'post-run DB mutation')
    else:
        require(manifest.get('preflight') == inventory['fixture']['preflight'], 'unverified Grade fixture')
        require(manifest.get('postflight') == inventory['fixture']['postflight'], 'unexpected Grade mutation')
        require(manifest.get('provisioningAccepted') is False and manifest.get('cliActivated') is False, 'fixture is not provisioning acceptance')
        require(re.fullmatch(r'[0-9a-f]{64}', manifest.get('sourceDigest', '')), 'Grade source digest')
        require(marker.get('sourceDigest') == manifest['sourceDigest'], 'stale Grade execution source')
        require(report['config'].get('metadata', {}).get('sourceDigest') == manifest['sourceDigest'], 'stale Grade JSON source')
        proof_path = directory / 'inactive-proof.json'
        require(proof_path.is_file() and not proof_path.is_symlink(), 'missing/nonregular INACTIVE proof')
        proof = json.loads(proof_path.read_text(encoding='utf-8'))
        require(proof.get('schemaVersion') == 1 and all(proof.get(key) == manifest[key] for key in
                ['runId', 'invocationId', 'headSha', 'sourceDigest']), 'foreign INACTIVE proof identity')
        require(proof.get('testId') == inventory['cases'][-1], 'foreign INACTIVE test ID')
        require(all(proof.get(key) is True for key in ['offeringInactive', 'activeDraftSetupCreated', 'ui403Observed',
                'studentPublishedSnapshotPreserved', 'otherStudentItemsEmpty']), 'incomplete INACTIVE behavior')
        digest = proof.get('snapshotSha256', '')
        require(re.fullmatch(r'[0-9a-f]{64}', digest), 'missing INACTIVE database snapshot digest')
        operations = proof.get('operations', [])
        require(len(operations) == 4 and {row.get('operation') for row in operations} == {'create', 'update', 'publish', 'republish'}, 'INACTIVE mutation inventory')
        require(all(row.get('status') == 403 and row.get('code') == 'FORBIDDEN' and
                    row.get('beforeSha256') == row.get('afterSha256') == digest for row in operations), 'INACTIVE write/denial mismatch')
        require(proof.get('uiWrites') == 2, 'INACTIVE UI mutation replay')
        require(proof.get('previousFiveCounts') == inventory['fixture']['originalFivePostflight'], 'original five-case fixture drift')
    start = timestamp(manifest['startedAt'])
    if suite == 'grade': require(proof_path.stat().st_mtime >= start - 1, 'stale INACTIVE proof')
    end = timestamp(marker['completedAt'])
    require(end >= start and marker.get('executed') is True and marker.get('status') == 'passed', 'not successful execution')
    require(marker.get('retries') == 0 and marker.get('workers') == 1, 'execution retry/worker configuration')
    for name in ['execution.json', 'results.json', 'junit.xml']:
        require(files[name].stat().st_mtime >= start - 1, 'stale ' + name)
    config = report['config']
    require(all(config.get('metadata', {}).get(key) == value for key, value in
                [('runId', run_id), ('invocationId', invocation_id), ('headSha', head_sha)]), 'stale JSON invocation')
    require(not any(str(arg) == '--list' or str(arg).startswith('--list=') for arg in config.get('argv', [])), 'discovery-only')
    require(config.get('workers') == 1, 'worker configuration')
    projects = config['projects']
    require(len(projects) == 1 and projects[0].get('name') == inventory['project'], 'foreign project')
    require(projects[0].get('retries') == 0 and projects[0].get('repeatEach') == 1, 'retry/repeat configuration')
    require(start - 1 <= timestamp(report['stats']['startTime']) <= end, 'JSON freshness')
    require(report['stats']['expected'] == len(expected), 'JSON execution count')
    require(all(report['stats'][key] == 0 for key in ['skipped', 'unexpected', 'flaky']), 'JSON skipped/failed/flaky')
    require(not report.get('errors'), 'JSON global errors')
    specs = []
    def visit(suites):
        for suite in suites:
            specs.extend(suite.get('specs', []))
            visit(suite.get('suites', []))
    visit(report['suites'])
    require(len(report['suites']) == 1 and report['suites'][0].get('file') == inventory['file']
            and not report['suites'][0].get('suites'), 'foreign/nested JSON suite')
    names = []
    for spec in specs:
        names.append(spec['title'])
        require(spec.get('file') == inventory['file'] and spec.get('ok') is True, 'foreign/failed spec')
        tests = spec['tests']
        require(len(tests) == 1, 'duplicate project execution')
        test = tests[0]
        require(test.get('projectName') == inventory['project'] and test.get('expectedStatus') == 'passed' and test.get('status') == 'expected', 'test outcome/project')
        results = test['results']
        require(len(results) == 1 and results[0].get('retry') == 0 and results[0].get('status') == 'passed' and not results[0].get('errors'), 'retry/nonexecution/failure')
    require(len(names) == len(expected) and set(names) == expected, 'dropped/duplicate/unexpected JSON cases')
    events = marker['cases']
    require(len(events) == len(expected) and {event['title'] for event in events} == expected, 'execution marker cases')
    require(all(event.get('retry') == 0 and event.get('status') == 'passed' and event.get('project') == inventory['project'] for event in events), 'execution marker outcomes')
    xml = files['junit.xml'].read_text(encoding='utf-8')
    require('<!DOCTYPE' not in xml.upper(), 'XML doctype')
    root = ET.fromstring(xml)
    require(root.tag == 'testsuites', 'XML root')
    require(root.get('id') == invocation_id, 'stale XML invocation')
    suites = root.findall('testsuite')
    require(len(suites) == 1 and suites[0].get('name') == inventory['file']
            and suites[0].get('hostname') == inventory['project'], 'foreign XML suite/project')
    require(start - 1 <= timestamp(suites[0].get('timestamp', '')) <= end, 'XML freshness')
    cases = root.findall('./testsuite/testcase')
    require(len(cases) == len(expected) and {case.get('name') for case in cases} == expected, 'dropped/duplicate/unexpected XML cases')
    require(len(root.findall('.//testcase')) == len(cases), 'nested XML testcase')
    require(all(case.get('classname') == inventory['file'] for case in cases), 'foreign XML class')
    for suite in [root] + list(root.findall('testsuite')):
        require(int(suite.get('tests', '-1')) == (len(cases) if suite is root else len(suite.findall('testcase'))), 'XML count')
        require(all(int(suite.get(key, '0')) == 0 for key in ['failures', 'errors', 'skipped', 'disabled']), 'XML failed/skipped/disabled')
    for tag in ['failure', 'error', 'skipped', 'disabled']:
        require(not list(root.iter(tag)), 'XML ' + tag)
    return len(expected)

def main():
    parser = argparse.ArgumentParser()
    for name in ['directory', 'run-id', 'invocation-id', 'expected-head']:
        parser.add_argument('--' + name, required=True)
    parser.add_argument("--suite", choices=["anonymous", "grade"], default="anonymous")
    args = parser.parse_args()
    try:
        count = verify(args.directory, args.run_id, args.invocation_id, args.expected_head, args.suite)
    except Exception as error:
        print(str(error)); return 1
    print(f'Playwright product evidence PASS: {count} exact cases, zero retry/skip')
    return 0

if __name__ == '__main__':
    raise SystemExit(main())
