"""#65/#91: verify a complete coverage measurement bundle before JaCoCo merge.

Integrity/reproducibility check only, not provisioning attestation or test acceptance.
A failed suite stays FAIL even when its execution data is measured. No ignore flag.
"""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import sys
from run_postgres_ci import inventory


def tree_digest(folder, pattern):
    files = sorted(folder.rglob(pattern))
    if not files:
        raise ValueError('Source or compiled classes missing')
    return hashlib.sha256(b''.join(p.relative_to(folder).as_posix().encode()+b'\0'+p.read_bytes()
        for p in files)).hexdigest()


def verify(root, directory, definitions=None, security=None):
    definitions = definitions or inventory(root)['definitions']
    security = security or json.loads((root/'scripts/s404_v7_review_inventory.json').read_text(encoding='utf-8'))
    metadata = json.loads((directory/'COVERAGE_INPUTS.json').read_text(encoding='utf-8'))
    if metadata.get('schemaVersion') != 1:
        raise ValueError('Coverage input schema')
    expected = {'unit', 'security', *definitions}
    records = metadata['records']
    if len(records) != len(expected) or {r['label'] for r in records} != expected:
        raise ValueError('Missing or duplicate suite input')
    classes = tree_digest(root/'backend/target/classes', '*.class')
    main = tree_digest(root/'backend/src/main/java', '*.java')
    if classes != metadata['compiledClassesSha256'] or main != metadata['backendMainSha256']:
        raise ValueError('Source or compiled classes changed; never mix executions')
    files = set(); unique = {}; executions = 0; failed_runs = []
    for record in records:
        name = record['file']; path = directory/name
        if Path(name).name != name or not name.endswith('.exec') or name in files:
            raise ValueError('Unsafe or duplicate execution filename')
        files.add(name)
        if not path.is_file() or not path.stat().st_size or hashlib.sha256(path.read_bytes()).hexdigest() != record['sha256']:
            raise ValueError('Missing, empty or changed execution data')
        if record['compiledClassesSha256'] != classes:
            raise ValueError('Execution class identity mismatch')
        cases = record['cases']; identities = [(c['class'], c['name']) for c in cases]
        if not cases or len(identities) != len(set(identities)):
            raise ValueError('Empty or duplicate testcase identity inside a run')
        definition = security if record['label'] == 'security' else definitions.get(record['label'])
        if definition:
            counts = {name:sum(c['class'] == name for c in cases) for name in {c['class'] for c in cases}}
            if counts != definition['classes']:
                raise ValueError('Suite testcase inventory mismatch')
            expected_cases = definition.get('testcases')
            if expected_cases and any(set(expected_cases[name]) != {c['name'] for c in cases if c['class'] == name} for name in expected_cases):
                raise ValueError('Source testcase identities differ')
        statuses = {c['status'] for c in cases}
        if not statuses <= {'PASS', 'FAIL', 'ERROR', 'SKIP'}:
            raise ValueError('Unknown testcase result')
        if record['mavenExit'] != 0 or statuses != {'PASS'}:
            failed_runs.append(record['label'])
        for c in cases:
            key = (c['class'], c['name']); previous = unique.get(key, 'PASS')
            rank = {'PASS':0, 'SKIP':1, 'FAIL':2, 'ERROR':3}
            unique[key] = max((previous, c['status']), key=rank.get)
        executions += len(cases)
    if {p.name for p in directory.glob('*.exec')} != files:
        raise ValueError('Undeclared execution data would enter the merge')
    return {'inputFiles':len(files), 'testExecutions':executions, 'uniqueTestcases':len(unique),
        'duplicateExecutionsNotCountedAgain':executions-len(unique), 'failedSuites':failed_runs,
        'uniqueResults':{s:sum(v == s for v in unique.values()) for s in ('PASS','FAIL','ERROR','SKIP')},
        'testStatus':'FAIL' if failed_runs else 'PASS', 'compiledClassesSha256':classes,
        'coverageStatus':'MEASUREMENT ONLY; not Sonar, independent QA, or final acceptance'}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--data-dir', type=Path, required=True)
    parser.add_argument('--merge', action='store_true', help='Generate the one combined XML after input verification; a failed test still returns1')
    args = parser.parse_args(); root = Path(__file__).resolve().parents[1]
    summary = verify(root, args.data_dir.resolve())
    if args.merge:
        prefix = [str(root/'backend/mvnw.cmd')] if sys.platform == 'win32' else ['bash','./mvnw']
        command = prefix + ['-B','-ntp','-Pintegration-coverage','-Dcoverage.review.exec-dir='+str(args.data_dir.resolve()),
            'jacoco:merge@coverage-review-merge','jacoco:report@coverage-review-report']
        output = root/'backend/target/coverage-review-merge.log'
        with output.open('wb') as log:
            result = subprocess.run(command, cwd=root/'backend', stdout=log, stderr=subprocess.STDOUT)
        text = output.read_text(encoding='utf-8',errors='replace')
        if result.returncode or any(marker in text for marker in ('does not match', 'do not match')):
            raise ValueError('JaCoCo merge/report failed or execution classes mismatch')
        report = root/'backend/target/site/jacoco-combined/jacoco.xml'
        if not report.is_file():
            raise ValueError('Combined report missing')
        summary['combinedXmlSha256'] = hashlib.sha256(report.read_bytes()).hexdigest()
    (root/'backend/target/coverage-review.json').write_text(json.dumps(summary,indent=2)+'\n',encoding='utf-8')
    print(json.dumps(summary))
    return 1 if summary['testStatus'] == 'FAIL' else 0


if __name__ == '__main__':
    raise SystemExit(main())
