"""S4-05 / #64: fail-closed PostgreSQL evidence and independent origin verification.

Never executes tests, extracts archives or changes input evidence.
Default CLI reads GitHub; explicit --offline checks retained evidence integrity only.
Identity metadata is supplied by the operator, not a cryptographic GitHub attestation.
"""
import argparse
from datetime import datetime
import hashlib
import io
import json
import os
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path, PurePosixPath
import re
import stat
import tempfile
import unicodedata
import zipfile
import xml.etree.ElementTree as ET

import run_postgres_ci as ci

ROOT = Path(__file__).resolve().parents[1]
CATEGORIES = ('unit', 'integration', 'contract', 'browser_e2e', 'f04')
STATUSES = ('PASS', 'FAIL', 'NOT RUN', 'MISSING EVIDENCE')
SHA = re.compile(r'[0-9a-f]{40}')
HASH = re.compile(r'[0-9a-f]{64}')
MAX_BYTES = 64 * 1024 * 1024


class EvidenceError(ValueError):
    pass


class MissingEvidence(ValueError):
    pass


def require(condition, message):
    if not condition:
        raise EvidenceError(message)


def integer(value):
    require(type(value) is int and value > 0, 'Expected positive integer')
    return value


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        require(key not in result, 'Duplicate JSON key')
        result[key] = value
    return result


def json_data(raw):
    return json.loads(raw, object_pairs_hook=unique_object,
                      parse_constant=lambda _: (_ for _ in ()).throw(ValueError('Nonfinite JSON')))


def checked_file(base, reference):
    require(isinstance(reference, dict), 'Expected file reference')
    require(isinstance(reference.get('path'), str) and reference['path'], 'Missing input path')
    require(HASH.fullmatch(reference.get('sha256', '')) is not None, 'Missing/invalid input SHA256')
    path = (base / reference['path']).resolve()
    if not path.is_file():
        raise MissingEvidence('Referenced input file is unavailable')
    require(path.stat().st_size <= MAX_BYTES, 'Input exceeds size limit')
    raw = path.read_bytes()
    require(hashlib.sha256(raw).hexdigest() == reference['sha256'], 'Input checksum mismatch')
    return raw


def timestamp(value):
    require(isinstance(value, str), 'Missing execution timestamp')
    parsed = datetime.fromisoformat(value.replace('Z', '+00:00'))
    require(parsed.tzinfo is not None, 'Execution timestamp needs timezone')
    return parsed


def merge_identity(manifest, base):
    identity = manifest['identity']
    for key in ('base_sha', 'pr_head_sha', 'tested_merge_sha'):
        require(SHA.fullmatch(identity[key]) is not None, 'Invalid source SHA')
    require(len({identity[key] for key in ('base_sha', 'pr_head_sha', 'tested_merge_sha')}) == 3,
            'Base, PR HEAD and tested merge must be distinct')
    integer(identity['pr_number'])
    raw = checked_file(base, manifest['merge_commit'])
    digest = hashlib.sha1(b'commit ' + str(len(raw)).encode() + b'\0' + raw).hexdigest()
    require(digest == identity['tested_merge_sha'], 'Merge commit Git object hash mismatch')
    headers = raw.split(b'\n\n', 1)[0].decode('utf-8').splitlines()
    parents = [line[7:] for line in headers if line.startswith('parent ')]
    require(parents == [identity['base_sha'], identity['pr_head_sha']], 'Merge parents differ from base/HEAD')
    trees = [line[5:] for line in headers if line.startswith('tree ')]
    require(len(trees) == 1 and SHA.fullmatch(trees[0]), 'Invalid merge source tree')
    return trees[0]


def trusted_github_url(url):
    """Fixed HTTPS API and GitHub Actions log storage; never operator-selected hosts."""
    try:
        parts = urllib.parse.urlsplit(url)
        host = parts.hostname or ''
        return (parts.scheme == 'https' and parts.port in (None, 443)
                and parts.username is None and parts.password is None and not parts.fragment
                and not any(ord(char) <= 32 or ord(char) == 127 for char in url)
                and (host == 'api.github.com' or any(
                    host.endswith(suffix) and len(host) > len(suffix)
                    for suffix in ('.blob.core.windows.net', '.actions.githubusercontent.com'))))
    except ValueError:
        return False


class GitHubRedirectHandler(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        require(trusted_github_url(newurl), 'Untrusted GitHub evidence redirect')
        redirected = super().redirect_request(req, fp, code, msg, headers, newurl)
        if redirected is not None:
            # Drop even same-origin credentials; never restore them on a later hop.
            for name in list(redirected.headers) + list(redirected.unredirected_hdrs):
                if name.lower() in ('authorization', 'proxy-authorization', 'cookie'):
                    redirected.remove_header(name)
        return redirected


def github_get(url, binary=False):
    require(trusted_github_url(url) and urllib.parse.urlsplit(url).hostname == 'api.github.com',
            'Untrusted GitHub API URL')
    request = urllib.request.Request(url, headers={
        'Accept': 'application/vnd.github+json', 'User-Agent': 'sis-evidence-verifier'})
    token = os.environ.get('GITHUB_TOKEN')
    if token:
        request.add_unredirected_header('Authorization', 'Bearer ' + token)
    # Scoped opener retains normal TLS validation, urllib redirect bounds and timeout.
    opener = urllib.request.build_opener(GitHubRedirectHandler())
    try:
        with opener.open(request, timeout=30) as response:
            raw = response.read(MAX_BYTES + 1)
    except (OSError, ValueError) as error:
        if isinstance(error, urllib.error.HTTPError):
            error.close()
        # HTTP errors can contain signed Location URLs; never expose their text.
        raise EvidenceError('GitHub evidence request failed') from None
    require(len(raw) <= MAX_BYTES, 'Remote evidence exceeds size limit')
    return raw if binary else json_data(raw)


def check_pr_decoration(run, identity):
    # This association can disappear after merge. Nested head/base SHAs track
    # current PR state, not the historical execution proved by head_sha/parents.
    prs = run['pull_requests']
    require(isinstance(prs, list) and (not prs or (
        len(prs) == 1 and isinstance(prs[0], dict)
        and type(prs[0].get('number')) is int and prs[0]['number'] == identity['pr_number'])),
        'Run PR association mismatch')


def verify_github(manifest, base, fetch=None):
    """Independent read-only API check; no retries and no credential output."""
    identity = manifest['identity']
    # Validate the repository before using it to build trusted API URLs.
    require(re.fullmatch(r'[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+', identity['repository']),
            'Invalid repository identity')
    prefix = 'https://api.github.com/repos/' + identity['repository']
    def get(path, binary=False):
        if fetch is not None:
            return fetch(path, binary)
        return github_get(prefix + path, binary)
    merge = get('/git/commits/' + identity['tested_merge_sha'])
    require(merge['sha'] == identity['tested_merge_sha'] and
            [parent['sha'] for parent in merge['parents']] == [identity['base_sha'], identity['pr_head_sha']] and
            merge['tree']['sha'] == merge_identity(manifest, base), 'Remote merge identity mismatch')
    for item in manifest['attempts']:
        path = f"/actions/runs/{identity['run_id']}/attempts/{item['attempt']}"
        remote = get(path)
        local = json_data(checked_file(base, item['run']))
        for key in ('id', 'run_attempt', 'head_sha', 'event'):
            require(remote[key] == local[key], 'Remote run identity mismatch')
        require(remote['repository']['full_name'] == local['repository']['full_name'],
                'Remote run repository mismatch')
        if 'id' in local['repository']:
            require(remote['repository']['id'] == local['repository']['id'], 'Remote repository ID mismatch')
        # Repository descriptions/pushed_at and PR decoration are mutable, not run identity.
        check_pr_decoration(local, identity)
        check_pr_decoration(remote, identity)
        jobs = []
        page = 1
        while True:
            data = get(path + f'/jobs?per_page=100&page={page}')
            jobs.extend(data['jobs'])
            require(len(jobs) <= data['total_count'] and page <= 100, 'Invalid remote jobs pagination')
            if len(jobs) == data['total_count']:
                break
            require(data['jobs'], 'Incomplete remote jobs pagination')
            page += 1
        local_jobs = json_data(checked_file(base, item['jobs']))['jobs']
        keys = ('id', 'run_id', 'name', 'status', 'conclusion', 'started_at', 'completed_at')
        normalized = lambda values: sorted(tuple(job.get(key) for key in keys) for job in values)
        require(normalized(jobs) == normalized(local_jobs), 'Remote job execution mismatch')
    for entry in manifest['evidence']:
        log = get(f"/actions/jobs/{integer(entry['job_id'])}/logs", binary=True)
        require(log == checked_file(base, entry['checkout_log']), 'Remote checkout log mismatch')
        if entry.get('artifact'):
            local = json_data(checked_file(base, entry['artifact']['metadata']))
            remote = get(f"/actions/artifacts/{integer(local['id'])}")
            for key in ('id', 'name', 'digest', 'workflow_run'):
                require(remote[key] == local[key], 'Remote artifact identity mismatch')
    return 'GitHub API verified; transport trust, not a signed attestation'


def snapshots(manifest, base):
    identity = manifest['identity']
    require(re.fullmatch(r'[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+', identity['repository']) is not None,
            'Invalid repository identity')
    for key in ('pr_head_sha', 'tested_merge_sha'):
        require(SHA.fullmatch(identity[key]) is not None, 'Invalid source SHA')
    integer(identity['run_id'])
    integer(identity['report_attempt'])
    merge_identity(manifest, base)
    result = {}
    for item in manifest['attempts']:
        attempt = integer(item['attempt'])
        require(attempt <= identity['report_attempt'] and attempt not in result, 'Duplicate/future attempt')
        run = json_data(checked_file(base, item['run']))
        require(run['id'] == identity['run_id'] and run['run_attempt'] == attempt,
                'Run/attempt identity mismatch')
        require(run['head_sha'] == identity['pr_head_sha'], 'Cross-SHA run evidence')
        require(run['repository']['full_name'] == identity['repository'], 'Cross-repository run evidence')
        require(run['event'] == 'pull_request', 'Only PR execution evidence is supported')
        check_pr_decoration(run, identity)
        data = json_data(checked_file(base, item['jobs']))
        require(type(data['total_count']) is int and data['total_count'] == len(data['jobs']),
                'Incomplete/paginated jobs snapshot')
        jobs = {}
        names = set()
        for job in data['jobs']:
            key = integer(job['id'])
            require(key not in jobs and job['name'] not in names, 'Duplicate job identity/name')
            require(job['run_id'] == identity['run_id'], 'Cross-run job evidence')
            jobs[key] = job
            names.add(job['name'])
        result[attempt] = jobs
    require(set(result) == set(range(1, identity['report_attempt'] + 1)),
            'Every attempt snapshot is required to identify original execution')
    return result


def provenance(entry, identity, attempts, base):
    original = integer(entry['execution_attempt'])
    current = identity['report_attempt']
    require(original <= current and original in attempts, 'Unknown/future execution attempt')
    job = attempts[original][integer(entry['job_id'])]
    reported = attempts[current][integer(entry['report_job_id'])]
    require(job['name'] == reported['name'], 'Job name changed across attempts')
    matches = [number for number, jobs in attempts.items() if any(
        candidate['name'] == job['name'] and all(candidate.get(key) == job.get(key)
        for key in ('started_at', 'completed_at', 'status', 'conclusion'))
        for candidate in jobs.values())]
    if job.get('conclusion') != 'skipped':
        require(original == min(matches), 'Execution attempt is not the earliest matching execution')
    if entry['category'] == 'integration':
        require(job['name'] == 'PostgreSQL integration (' + entry['profile'] + ')', 'Wrong profile job')
    inherited = original < current
    if inherited:
        require(job['status'] == 'completed' and job['conclusion'] == 'success',
                'Only successful original execution can be inherited')
    for key in ('started_at', 'completed_at', 'status', 'conclusion'):
        require(job.get(key) == reported.get(key), 'Execution changed; not inherited evidence')
    if not inherited:
        require(job['id'] == reported['id'], 'Same-attempt job identity mismatch')
    result = {'execution_attempt': original, 'report_attempt': current,
              'original_job_id': job['id'], 'report_job_id': reported['id'],
              'job_name': job['name'], 'job_conclusion': job.get('conclusion'),
              'inherited': inherited, 'started_at': job.get('started_at'),
              'completed_at': job.get('completed_at')}
    require(job['status'] == 'completed', 'Job execution has not completed')
    if job.get('conclusion') == 'skipped':
        return result
    require(timestamp(job['completed_at']) >= timestamp(job['started_at']), 'Reversed execution timestamps')
    log = checked_file(base, entry['checkout_log']).decode('utf-8-sig')
    # checkout's git log -1 emits the full tested SHA on its own timestamped line.
    # Parse command/output adjacency, never a SHA mentioned in a merge message.
    lines = [re.sub(r'^\d{4}-\d\d-\d\dT[0-9:.]+Z ', '', line)
             for line in log.splitlines()]
    outputs = [lines[index + 1] for index, line in enumerate(lines[:-1])
               if re.fullmatch(r'\[command\].*[/\\]git log -1 --format=%H', line)]
    require(outputs == [identity['tested_merge_sha']],
            'Tested merge SHA not proven by unique checkout command output')
    standalone = [line for line in lines if SHA.fullmatch(line)]
    require(standalone == outputs, 'Mixed checkout source identities')
    checkout = [line for line in lines if '[command]' in line and 'git checkout ' in line]
    require(len(checkout) == 1 and checkout[0].endswith(
        f"refs/remotes/pull/{identity['pr_number']}/merge"), 'Checkout PR ref mismatch')
    require(timestamp(job['started_at']) <= timestamp(log.split(' ', 1)[0]) <=
            timestamp(job['completed_at']), 'Checkout log outside original job execution')
    return result


def archive_members(raw):
    require(len(raw) <= MAX_BYTES, 'ZIP exceeds size limit')
    members = {}
    aliases = set()
    with zipfile.ZipFile(io.BytesIO(raw)) as archive:
        entries = archive.infolist()
        require(0 < len(entries) <= 2048, 'Invalid ZIP member count')
        require(sum(info.file_size for info in entries) <= MAX_BYTES, 'Expanded ZIP exceeds limit')
        for info in entries:
            name = info.filename
            path = PurePosixPath(name)
            require(info.orig_filename == name and name and '\\' not in name and ':' not in name and not path.is_absolute()
                    and not any(unicodedata.category(char).startswith('C') for char in name)
                    and all(part not in ('', '.', '..') and not part.endswith((' ', '.'))
                            for part in name.rstrip('/').split('/')), 'Unsafe ZIP path')
            require(all(not re.fullmatch(r'(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(?:\..*)?', part)
                        for part in path.parts), 'Reserved ZIP path')
            alias = unicodedata.normalize('NFC', name.rstrip('/')).casefold()
            require(alias not in aliases, 'Duplicate/ambiguous ZIP member')
            aliases.add(alias)
            mode = info.external_attr >> 16
            require(not stat.S_ISLNK(mode) and not (info.flag_bits & 1), 'Symlink/encrypted ZIP member')
            require(info.file_size <= 16 * 1024 * 1024, 'ZIP member exceeds limit')
            if info.is_dir():
                continue
            members[name] = archive.read(info)  # CRC is verified by zipfile; no extraction.
    require('SHA256SUMS' in members, 'Missing member checksum manifest')
    hashes = {}
    for line in members['SHA256SUMS'].decode('utf-8').splitlines():
        match = re.fullmatch(r'([0-9a-f]{64})  (.+)', line)
        require(match is not None, 'Malformed member checksum manifest')
        digest, name = match.groups()
        require(name not in hashes and name != 'SHA256SUMS', 'Duplicate/self member checksum')
        hashes[name] = digest
    require(set(hashes) == set(members) - {'SHA256SUMS'}, 'Unlisted/missing checksum members')
    for name, digest in hashes.items():
        require(hashlib.sha256(members[name]).hexdigest() == digest, 'Member checksum mismatch')
    return members


def integration(entry, identity, proof, definition, base):
    reference = entry.get('artifact')
    if reference is None:
        raise MissingEvidence('Artifact unavailable; test execution is unknown')
    metadata = json_data(checked_file(base, reference['metadata']))
    require(type(metadata['id']) is int and metadata['id'] > 0, 'Invalid artifact ID')
    expected_name = f"postgres-{entry['profile']}-{identity['run_id']}-{proof['execution_attempt']}"
    require(metadata['name'] == expected_name, 'Artifact original attempt/profile mismatch')
    run = metadata['workflow_run']
    require(run['id'] == identity['run_id'] and run['head_sha'] == identity['pr_head_sha'],
            'Cross-SHA/run artifact evidence')
    raw = checked_file(base, reference['zip'])
    require(metadata['digest'] == 'sha256:' + hashlib.sha256(raw).hexdigest(), 'Artifact digest mismatch')
    members = archive_members(raw)
    if 'result.json' not in members:
        raise MissingEvidence('Runner result JSON unavailable')
    result = json_data(members['result.json'])
    require(result['profile'] == entry['profile'] and type(result['expected']) is int
            and result['expected'] == definition['expected'], 'Runner result profile/count mismatch')
    require(result['status'] in ('PASS', 'FAIL'), 'Malformed runner status')
    require(type(result.get('counts')) is dict, 'Malformed runner counts')
    if result['counts']:
        counts = result['counts']
        require(set(counts) == {'tests', 'failures', 'errors', 'skipped', 'classes'}, 'Malformed count fields')
        require(all(type(counts[key]) is int and counts[key] >= 0
                    for key in ('tests', 'failures', 'errors', 'skipped')), 'Malformed numeric counts')
        require(isinstance(counts['classes'], dict) and all(
            isinstance(name, str) and type(value) is int and value > 0
            for name, value in counts['classes'].items()), 'Malformed class counts')
    require(result.get('maven_exit') is None or type(result['maven_exit']) is int, 'Malformed Maven exit')
    if result['status'] == 'FAIL':
        # A runner failure is not automatically an application regression or zero executed tests.
        return {'status': 'FAIL', 'tests': None, 'detail': 'Runner reported failure; see original diagnostics',
                'maven_exit': result.get('maven_exit'), 'artifact_id': metadata['id']}
    require(proof['job_conclusion'] == 'success' and result.get('maven_exit') == 0
            and not result.get('error'), 'Inconsistent PASS/job/Maven result')
    xmls = {name: data for name, data in members.items()
            if name.startswith('failsafe-reports-TEST-') and name.endswith('.xml')}
    if not xmls:
        raise MissingEvidence('PASS claimed but Failsafe XML unavailable; execution unknown')
    # Reuse the existing exact suite/testcase validator. Only verified XML bytes are copied
    # to temporary files; the original ZIP and its member metadata remain untouched.
    with tempfile.TemporaryDirectory(prefix='sis-evidence-') as folder:
        target = Path(folder)
        for index, data in enumerate(xmls.values()):
            require('\x00' not in data.decode('utf-8'), 'XML must be UTF-8 without NUL bytes')
            (target / f'TEST-{index}.xml').write_bytes(data)
        counts = ci.verify_reports(target, definition['classes'],expected_cases=definition.get('testcases'))
    require(result['counts'] == counts, 'Result JSON differs from exact XML counts')
    return {'status': 'PASS', 'tests': counts['tests'], 'classes': counts['classes'],
            'maven_exit': 0, 'artifact_id': metadata['id'],
            'detail': 'Artifact digest, all member checksums, runner result and exact XML verified'}


def generate(manifest, base, root=ROOT):
    require(type(manifest['schema_version']) is int and manifest['schema_version'] == 1,
            'Unsupported manifest version')
    inventory = ci.inventory(root)
    identity = manifest['identity']
    attempts = snapshots(manifest, base)
    mandatory = manifest['required_categories']
    require(isinstance(mandatory, list) and len(set(mandatory)) == len(mandatory)
            and set(mandatory) <= set(CATEGORIES) and 'integration' in mandatory,
            'Integration must be mandatory; invalid required categories')
    entries = manifest['evidence']
    require(isinstance(entries, list), 'Evidence must be an array')
    selected = {}
    for entry in entries:
        require(entry['category'] == 'integration', 'Only integration artifact validation is supported in this slice')
        profile = entry['profile']
        require(profile in inventory['profiles'] and profile not in selected, 'Unexpected/duplicate profile result')
        selected[profile] = entry
    rows = []
    seen_executions = set()
    for profile in inventory['profiles']:
        row = {'category': 'integration', 'profile': profile, 'status': 'MISSING EVIDENCE',
               'tests': None, 'detail': 'No selected evidence; execution unknown'}
        entry = selected.get(profile)
        if entry is not None:
            try:
                proof = provenance(entry, identity, attempts, base)
                row['provenance'] = proof
                key = (proof['original_job_id'], proof['execution_attempt'])
                require(key not in seen_executions, 'Duplicate execution selected')
                seen_executions.add(key)
                if proof['job_conclusion'] == 'skipped':
                    row.update(status='NOT RUN', detail='Job explicitly skipped in execution metadata')
                else:
                    row.update(integration(entry, identity, proof, inventory['definitions'][profile], base))
            except MissingEvidence as error:
                row.update(status='MISSING EVIDENCE', detail=str(error))
            except (ValueError, KeyError, TypeError, OSError, zipfile.BadZipFile, RuntimeError, ET.ParseError) as error:
                row.update(status='FAIL', detail='Invalid/inconsistent evidence: ' + (str(error) if type(error) is EvidenceError else type(error).__name__))
        rows.append(row)
    categories = {}
    for category in CATEGORIES:
        group = [row for row in rows if row['category'] == category]
        status = ('FAIL' if any(row['status'] == 'FAIL' for row in group) else
                  'MISSING EVIDENCE' if not group or any(row['status'] == 'MISSING EVIDENCE' for row in group) else
                  'NOT RUN' if any(row['status'] == 'NOT RUN' for row in group) else 'PASS')
        categories[category] = {'status': status, 'mandatory': category in mandatory,
                                'verified_tests': sum(row['tests'] or 0 for row in group),
                                'detail': ('Exact inventory profiles, counted once' if group else
                                           'Outside integration verifier; not evaluated, execution unknown')}
    required = [value['status'] for value in categories.values() if value['mandatory']]
    overall = 'PASS' if all(value == 'PASS' for value in required) else (
        'FAIL' if 'FAIL' in required else 'MISSING EVIDENCE' if 'MISSING EVIDENCE' in required else 'NOT RUN')
    return {'schema_version': 1, 'identity': identity, 'inventory_snapshot': inventory['snapshot'],
            'expected_integration_tests': inventory['expected'], 'status': overall,
            'categories': categories, 'results': rows,
            'limitations': ['Offline operator-supplied metadata is not a signed GitHub attestation.',
                            'PASS covers selected mandatory categories only; no final product acceptance.',
                            'Only PostgreSQL integration artifacts are validated in S4-05-A.',
                            'Failure diagnostics do not by themselves classify an application regression.',
                            'PR decoration may change or be absent; execution head, merge parents and checkout PR ref bind historical evidence.']}


def cell(value):
    return str(value).replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;').replace('|', '\\|').replace('\n', ' ').replace('\r', ' ')


def markdown(report):
    lines = ['# S4-05-A integration evidence report', '', 'Related: Issue #64.', '',
             '**Status: ' + cell(report['status']) + '**', '']
    for name, value in report.get('identity', {}).items():
        lines.append(f'- {cell(name)}: {cell(value)}')
    if report.get('authenticity'):
        lines += ['Origin verification: ' + cell(report['authenticity']), '']
    lines += ['', '| Category | Status | Mandatory | Verified tests |', '| --- | --- | --- | ---: |']
    for category, value in report.get('categories', {}).items():
        lines.append(f"| {category} | {value['status']} | {value['mandatory']} | {value['verified_tests']} |")
    lines += ['', '| Profile | Status | Verified tests | Original attempt/job | Report attempt/job | Inherited | Detail |',
              '| --- | --- | ---: | --- | --- | --- | --- |']
    for row in report.get('results', []):
        proof = row.get('provenance', {})
        original = f"{proof.get('execution_attempt', '?')}/{proof.get('original_job_id', '?')}"
        current = f"{proof.get('report_attempt', '?')}/{proof.get('report_job_id', '?')}"
        lines.append('| ' + ' | '.join(cell(value) for value in (
            row['profile'], row['status'], row['tests'] if row['tests'] is not None else 'unknown',
            original, current, proof.get('inherited', 'unknown'), row['detail'])) + ' |')
    for row in report.get('results', []):
        proof = row.get('provenance')
        if proof:
            lines += ['', f"{cell(row['profile'])}: {cell(proof.get('started_at'))} → {cell(proof.get('completed_at'))}"]
    lines += ['', *('- ' + cell(item) for item in report.get('limitations', []))]
    return '\n'.join(lines) + '\n'


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--manifest', type=Path, required=True)
    parser.add_argument('--output', type=Path, required=True, help='New directory; existing paths are never overwritten')
    parser.add_argument('--offline', action='store_true', help='Integrity only; explicitly omit independent GitHub origin verification')
    parser.add_argument('--require-complete', action='store_true', help='Also require all five evidence categories PASS')
    args = parser.parse_args(argv)
    require(not args.output.exists(), 'Output must be a fresh directory')
    try:
        require(args.manifest.stat().st_size <= MAX_BYTES, 'Manifest exceeds size limit')
        manifest = json_data(args.manifest.read_bytes())
        report = generate(manifest, args.manifest.resolve().parent)
        report['authenticity'] = ('OFFLINE: origin unverified' if args.offline else
                                  verify_github(manifest, args.manifest.resolve().parent))
        if args.require_complete and any(item['status'] != 'PASS' for item in report['categories'].values()):
            report['status'] = 'MISSING EVIDENCE' if report['status'] == 'PASS' else report['status']
    except (MissingEvidence, FileNotFoundError) as error:
        report = {'schema_version': 1, 'status': 'MISSING EVIDENCE', 'error_type': type(error).__name__,
                  'limitations': ['Required identity metadata unavailable; execution unknown.']}
    except (ValueError, KeyError, TypeError, OSError) as error:
        report = {'schema_version': 1, 'status': 'FAIL', 'error_type': type(error).__name__,
                  'limitations': ['Invalid/incomplete manifest or identity metadata; no PASS established.']}
    # Never create output inside an input directory tree: use a new sibling directory.
    require(not args.output.resolve().is_relative_to(args.manifest.resolve().parent),
            'Output must be outside the manifest/input directory')
    args.output.mkdir(parents=True, exist_ok=False)
    (args.output / 'report.json').write_text(json.dumps(report, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')
    (args.output / 'report.md').write_text(markdown(report), encoding='utf-8')
    print(report['status'])
    return 0 if report['status'] == 'PASS' else 1


if __name__ == '__main__':
    raise SystemExit(main())
