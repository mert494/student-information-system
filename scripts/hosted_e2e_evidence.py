"""Issue #64. Last step of the hosted Playwright pilot.

Product evidence is judged by the reviewed verifier of the tested source, called here with the pinned SHA;
this file adds no second verifier. It also checks the synthetic reports and copies only known report files.
The repository is public, so one file that looks like it holds a credential, or any browser recording, blocks the whole upload.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET

KNOWN_FILES = ('run.json', 'execution.json', 'results.json', 'junit.xml', 'source.json',
               'backend.log', 'frontend.log', 'command-error.log')
CREDENTIAL = re.compile(
    rb'eyJ[\w-]{8,}\.[\w-]{8,}|\$argon2|-----BEGIN [A-Z ]*PRIVATE KEY'
    rb'|(?i:bearer\s+|(?:password|passwd|secret|token)["\']?\s*[:=]\s*["\']?)[\w+/.=-]{16,}'
    rb'|fill\(\\*["\'](?!e2e-)[\w-]{24,}')  # a failed Playwright step prints the typed value; fixture user names start with e2e-
RECORDINGS = ('.zip', '.webm', '.png', '.jpg', '.jpeg')  # trace, video, screenshot
REQUIRED_CASE = 'INACTIVE'  # PO decision in #60: Grade changes in an INACTIVE CourseOffering are rejected with 403


def synthetic(directory, passed):
    """The positive run has exactly one passed case; the negative control exactly one failed case."""
    stats = json.loads((directory / 'results.json').read_text(encoding='utf-8'))['stats']
    seen = [stats[key] for key in ('expected', 'unexpected', 'flaky', 'skipped')]
    root = ET.parse(directory / 'junit.xml').getroot()
    xml = [len(root.findall('.//testcase')), len(root.findall('.//testcase/failure'))]
    if seen != [int(passed), int(not passed), 0, 0] or xml != [1, int(not passed)]:
        raise ValueError(f'unexpected counts JSON {seen}, XML {xml}')
    return '1 passed' if passed else '1 failed, as required'


def product(source, directory, sha, suite):
    invocation = json.loads((directory / 'run.json').read_text(encoding='utf-8'))['invocationId']
    result = subprocess.run(
        [sys.executable, '-B', str(source / 'scripts/verify_playwright_evidence.py'), '--suite', suite, '--directory', str(directory),
         '--run-id', directory.name, '--invocation-id', invocation, '--expected-head', sha], capture_output=True, text=True)
    if result.returncode:
        raise ValueError(result.stdout.strip() or 'the verifier failed')
    if suite == 'grade':  # the verifier has just proven that every case of this list ran and passed
        cases = json.loads((source / 'scripts/grade_product_inventory.json').read_text(encoding='utf-8'))['cases']
        if not any(REQUIRED_CASE in case for case in cases):
            raise ValueError(f'{len(cases)} cases passed, but the source has no {REQUIRED_CASE} CourseOffering case')
    return result.stdout.strip()


def collect(source, sha, key, output):
    """Return (rows, safe). A row is (suite, passed, detail)."""
    product_root, synthetic_root = source / '_local/product-e2e', source / '_local/s4-06'
    suites = [('synthetic', synthetic_root / f'{key}-pass', lambda d: synthetic(d, True)),
              ('negative-control', synthetic_root / f'{key}-fail', lambda d: synthetic(d, False)),
              ('anonymous', product_root / f'{key}-anon', lambda d: product(source, d, sha, 'anonymous')),
              ('grade', product_root / f'{key}-grade', lambda d: product(source, d, sha, 'grade'))]
    output.mkdir()
    rows, blocked = [], []
    for name, directory, check in suites:
        try:
            rows.append((name, True, check(directory)))
        except (OSError, ValueError, KeyError, TypeError, ET.ParseError) as error:
            rows.append((name, False, f'{type(error).__name__}: {error}'))
        if directory.parent == product_root:  # these pages hold tokens and passwords; the synthetic page does not
            blocked += [f'{name}/{path.name} (recording)' for path in sorted(directory.rglob('*')) if path.suffix.lower() in RECORDINGS]
        for file in (directory / item for item in KNOWN_FILES):
            if file.is_file() and not file.is_symlink():
                if CREDENTIAL.search(file.read_bytes()):
                    blocked.append(f'{name}/{file.name}')
                (output / name).mkdir(exist_ok=True)
                shutil.copyfile(file, output / name / file.name)
    if blocked:
        shutil.rmtree(output)  # only the copies made above; the names are reported, never the match
        rows.append(('credential and recording scan', False, 'upload blocked by ' + ', '.join(blocked)))
        return rows, False
    rows.append(('credential and recording scan', True, 'no credential in the selected files, no recording'))
    files = sorted(path for path in output.rglob('*') if path.is_file())
    (output / 'SHA256SUMS').write_text(''.join(
        f'{hashlib.sha256(path.read_bytes()).hexdigest()}  {path.relative_to(output).as_posix()}\n' for path in files), encoding='utf-8')
    return rows, bool(files)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source', type=Path, required=True)
    parser.add_argument('--sha', required=True)
    parser.add_argument('--run-key', required=True)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    rows, safe = collect(args.source.resolve(), args.sha, args.run_key, args.output)
    ok = all(passed for _, passed, _ in rows)
    lines = [f'Hosted Playwright pilot, source `{args.sha}`: **{"PASS" if ok else "FAIL"}**', '',
             '| Suite | Result | Detail |', '| --- | --- | --- |']
    lines += [f'| {name} | {"PASS" if passed else "FAIL"} | {detail.replace("|", "/").replace(chr(10), " ")} |' for name, passed, detail in rows]
    lines += ['', 'Synthetic fixtures only. Not provisioning, deployment or product acceptance.']
    print('\n'.join(lines))
    for variable, text in (('GITHUB_STEP_SUMMARY', '\n'.join(lines) + '\n'), ('GITHUB_OUTPUT', f'safe={str(safe).lower()}\n')):
        if os.environ.get(variable):
            with open(os.environ[variable], 'a', encoding='utf-8') as target:
                target.write(text)
    return 0 if ok else 1


if __name__ == '__main__':
    raise SystemExit(main())
