"""AD-CI-01 (#52): explicit inventory, isolated service databases and fail-closed Failsafe evidence.

No Docker provisioning/deletion, application behavior or database schema is implemented here.
GitHub Actions owns the ephemeral PostgreSQL service; credentials come only from its environment.
"""
import argparse
import copy
import base64
import hashlib
import html
import json
import os
from pathlib import Path
import re
import secrets
import subprocess
import time
import xml.etree.ElementTree as ET

NS = {'m': 'http://maven.apache.org/POM/4.0.0'}
CONTRACT = Path(__file__).with_name('postgres_ci_inventory.json')
ACCOUNTS = Path(__file__).with_name('sis_database_accounts.sql')

def snapshot_definitions(contract, snapshot):
    selected=contract['snapshots'][snapshot]
    overrides=selected.get('profile_overrides',{})
    if set(overrides)-set(selected['profiles']):raise ValueError('Override outside snapshot profiles')
    result={name:copy.deepcopy(contract['profiles'][name]) for name in selected['profiles']}
    for name,change in overrides.items():
        if set(change)!={'expected','classes'}:raise ValueError('Only explicit testcase count/identity overrides permitted')
        result[name].update(copy.deepcopy(change))
    if 'testcases' in selected:
        cases=selected['testcases']
        if set(cases)!={c for d in result.values() for c in d['classes']}:raise ValueError('Exact testcase inventory incomplete')
        for definition in result.values():
            for name,count in definition['classes'].items():
                if not isinstance(cases[name],list) or len(cases[name])!=count or len(set(cases[name]))!=count or not all(isinstance(x,str) and x for x in cases[name]):raise ValueError('Invalid exact testcase inventory')
            definition['testcases']={name:cases[name] for name in definition['classes']}
    return result


def read_xml(path):
    raw = path.read_bytes()
    if b'<!DOCTYPE' in raw.upper() or b'<!ENTITY' in raw.upper():
        raise ValueError('DTD/entity declarations are not permitted in CI XML')
    return ET.fromstring(raw)


def inventory(root, contract_path=CONTRACT):
    """Only the reviewed V1 foundation or complete V1-V6 inventory is accepted; no subset fallback."""
    contract = json.loads(contract_path.read_text(encoding='utf-8'))
    pom = read_xml(root / 'backend/pom.xml')
    found = {}
    for profile in pom.findall('m:profiles/m:profile', NS):
        name = profile.findtext('m:id', namespaces=NS)
        plugins = [p for p in profile.findall('.//m:plugin', NS)
                   if p.findtext('m:artifactId', namespaces=NS) == 'maven-failsafe-plugin']
        if not plugins:
            continue
        if name in found or len(plugins) != 1:
            raise ValueError('Duplicate Failsafe profile/plugin')
        plugin = plugins[0]
        goals = {g.text for g in plugin.findall('.//m:goals/m:goal', NS)}
        if not {'integration-test', 'verify'} <= goals:
            raise ValueError('Failsafe integration-test and verify goals are both required: ' + name)
        if plugin.findtext('m:configuration/m:failIfNoTests', namespaces=NS) != 'true':
            raise ValueError('failIfNoTests=true is required: ' + name)
        for option in ('skip', 'skipTests', 'skipITs', 'testFailureIgnore'):
            value = plugin.findtext('m:configuration/m:' + option, default='false', namespaces=NS)
            if value != 'false':
                raise ValueError('Failsafe skipping/ignore option is forbidden: ' + name)
        found[name] = [x.text for x in plugin.findall('m:configuration/m:includes/m:include', NS)]
    migrations = sorted(p.name for p in (root / 'backend/src/main/resources/db/migration').rglob('*.sql'))
    matches = [key for key, value in contract['snapshots'].items()
               if set(value['profiles']) == set(found) and sorted(value['migrations']) == migrations]
    if len(matches) != 1:
        raise ValueError('Unapproved/incomplete profile or migration inventory; no suites may be silently skipped')
    snapshot = matches[0]
    profiles = contract['snapshots'][snapshot]['profiles']
    definitions = snapshot_definitions(contract, snapshot)
    required_classes = set()
    for name in profiles:
        definition = definitions[name]
        suite_prefix = definition.get('suite_database_prefix')
        if suite_prefix is not None:
            # The suite creates one fresh database per case itself; execute() checks exactly that afterwards.
            if not re.fullmatch(r'sis_[a-z_]+_', suite_prefix) or definition['databases'] or definition['url_variables']:
                raise ValueError('Suite-owned databases need one safe prefix and no runner databases: ' + name)
        elif len(definition['databases']) != len(definition['url_variables']) or not definition['databases']:
            raise ValueError('Every database needs an explicit URL mapping: ' + name)
        if not definition['classes'] or any(not isinstance(count, int) or count <= 0 for count in definition['classes'].values()):
            raise ValueError('Positive explicit class counts are required: ' + name)
        if found[name] != definition['includes']:
            raise ValueError('Unexpected Failsafe includes: ' + name)
        if definition['expected'] != sum(definition['classes'].values()):
            raise ValueError('Contract count disagrees with class inventory: ' + name)
        if not all(re.fullmatch(r'[a-z_]+', prefix) for prefix in definition['databases']):
            raise ValueError('Unsafe database prefix in contract')
        for class_name in definition['classes']:
            source = root / 'backend/src/test/java' / (class_name.replace('.', '/') + '.java')
            if not source.is_file():
                raise ValueError('Required integration class is missing: ' + class_name)
            required_classes.add(class_name)
    # A truncated combined candidate cannot masquerade as the two-test foundation.
    for definition in contract['profiles'].values():
        for class_name in definition['classes']:
            source = root / 'backend/src/test/java' / (class_name.replace('.', '/') + '.java')
            if source.is_file() and class_name not in required_classes:
                raise ValueError('Integration source exists outside the declared profile inventory: ' + class_name)
    total = sum(definitions[name]['expected'] for name in profiles)
    if total != contract['snapshots'][snapshot]['expected']:
        raise ValueError('Snapshot total differs from its reviewed explicit count')
    return {'snapshot': snapshot, 'profiles': profiles, 'expected': total,
            'definitions': definitions}


def verify_reports(folder, expected_classes, started=None, expected_cases=None):
    """Validate root counts AND actual testcases. Duplicate, stale or foreign suites never count."""
    reports = sorted(folder.glob('TEST-*.xml'))
    if not reports:
        raise ValueError('Required Failsafe XML reports are missing')
    classes = {}
    for path in reports:
        if started is not None and path.stat().st_mtime < started:
            raise ValueError('Stale Failsafe report: ' + path.name)
        suite = read_xml(path)
        name = suite.get('name')
        if suite.tag != 'testsuite' or name not in expected_classes or name in classes:
            raise ValueError('Unexpected or duplicate Failsafe suite identity')
        counts = {}
        for key in ('tests', 'failures', 'errors', 'skipped'):
            raw = suite.get(key, '')
            if not re.fullmatch(r'\d+', raw):
                raise ValueError('Invalid/missing Failsafe count: ' + key)
            counts[key] = int(raw)
        cases = suite.findall('testcase')
        if len(cases) != counts['tests'] or counts['tests'] != expected_classes[name]:
            raise ValueError('Missing/zero/incorrect testcase count: ' + name)
        if any(counts[key] for key in ('failures', 'errors', 'skipped')):
            raise ValueError('Failed, errored or skipped integration suite: ' + name)
        identities = set()
        for case in cases:
            identity = (case.get('classname'), case.get('name'))
            if identity[0] != name or not identity[1] or identity in identities:
                raise ValueError('Invalid/duplicate/foreign testcase identity')
            identities.add(identity)
            if any(case.find(key) is not None for key in ('failure', 'error', 'skipped', 'flakyFailure', 'flakyError')):
                raise ValueError('Unreported failed/errored/skipped testcase')
        if expected_cases is not None and {identity[1] for identity in identities}!=set(expected_cases.get(name,[])):
            raise ValueError('Testcase identities differ from exact source inventory: '+name)
        classes[name] = counts['tests']
    if classes != expected_classes:
        raise ValueError('Required integration suite missing')
    return {'tests': sum(classes.values()), 'failures': 0, 'errors': 0, 'skipped': 0, 'classes': classes}


def wait_ready(sql, timeout=120, monotonic=time.monotonic, sleep=time.sleep):
    deadline = monotonic() + timeout
    last = 'No authenticated TCP SQL response'
    while monotonic() < deadline:
        try:
            value = sql("select current_setting('server_version'), pg_is_in_recovery(), current_setting('server_encoding')",
                        timeout=min(5, max(.1, deadline - monotonic())))
            fields = value.strip().split('|')
            if len(fields) == 3 and fields[0].split()[0] == '18.7' and fields[1:] == ['f', 'UTF8']:
                return value
            last = 'Wrong PostgreSQL version, recovery state or encoding'
        except (RuntimeError, subprocess.TimeoutExpired) as error:
            last = str(error)
        sleep(min(1, max(0, deadline - monotonic())))
    raise RuntimeError('Final PostgreSQL TCP SQL readiness timed out: ' + last)


def sanitize(value, sensitive, root):
    for secret in sensitive:
        if secret:
            value = value.replace(html.escape(secret), '[REDACTED]').replace(secret, '[REDACTED]')
    value = re.sub(r'\beyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\b', '[REDACTED_JWT]', value)
    value = re.sub(r'\$argon2id\$[^\s<>"\']+', '[REDACTED_PASSWORD_HASH]', value)
    return value.replace(str(root), '[WORKSPACE]')


def require_results(results):
    if set(results) != {'backend', 'frontend', 'inventory', 'postgres'} or any(value != 'success' for value in results.values()):
        raise ValueError('All backend/frontend/inventory/PostgreSQL jobs must succeed; skipped/cancelled is failure')


def execute(root, profile, definition, out, env):
    result = {'profile': profile, 'expected': definition['expected'], 'status': 'FAIL', 'counts': {}, 'maven_exit': None}
    sensitive = [env.get(name, '') for name in ('PGPASSWORD', 'PGUSER', 'SPRING_DATASOURCE_PASSWORD', 'SIS_AUTH_JWT_SECRET_BASE64')]
    def write(name, value):
        (out / name).write_text(sanitize(value, sensitive, root), encoding='utf-8')
    def sql(query, timeout=10, port=None, database=None):
        completed = subprocess.run(['psql', '-X', '-v', 'ON_ERROR_STOP=1', '-At', '-c', query],
                                   env={**env, 'PGPORT': port or env['PGPORT'], 'PGDATABASE': database or env['PGDATABASE']},
                                   capture_output=True, text=True, timeout=timeout)
        if completed.returncode:
            raise RuntimeError('SQL failed: ' + sanitize(completed.stderr, sensitive, root))
        return completed.stdout
    def provision(database, port, passwords):
        """S4-04: the two approved logins, created by the SQL that Compose uses. Passwords stay in the environment."""
        completed = subprocess.run(['psql', '-X', '-q', '-v', 'ON_ERROR_STOP=1', '-f', '-'], input=ACCOUNTS.read_text(encoding='utf-8'),
                                   env={**env, **passwords, 'PGPORT': port, 'PGDATABASE': database}, capture_output=True, text=True, timeout=30)
        if completed.returncode:
            raise RuntimeError('Database account setup failed: ' + sanitize(completed.stderr, sensitive, root))
    try:
        if not env.get('PGUSER') or not env.get('PGPASSWORD'):
            raise ValueError('Dedicated disposable CI PostgreSQL credentials are required')
        if env.get('PGHOST') != '127.0.0.1' or env.get('PGDATABASE') != 'postgres':
            raise ValueError('Only the isolated loopback CI service is allowed')
        if not env.get('PGPORT', '').isdigit() or not 1 <= int(env['PGPORT']) <= 65535:
            raise ValueError('Explicit valid PostgreSQL TCP port is required')
        databases = [prefix + secrets.token_hex(6) for prefix in definition['databases']]
        # The start guard accepts one SIS database per server, so every declared database gets a disposable server of its own.
        ports = (env.get('SIS_CI_POSTGRES_PORTS') or env['PGPORT']).split(',')
        if ports[0] != env['PGPORT'] or len(set(ports)) != len(ports) or not all(re.fullmatch('[1-9][0-9]{0,4}', port) and int(port) <= 65535 for port in ports):
            raise ValueError('SIS_CI_POSTGRES_PORTS must name different valid ports, PGPORT first')
        if len(ports) < len(databases):
            raise ValueError('Every declared database needs its own disposable server: SIS_CI_POSTGRES_PORTS names %d of %d' % (len(ports), len(databases)))
        ports = ports[:max(1, len(databases))]
        write('readiness.log', ''.join(wait_ready(lambda query, timeout, port=port: sql(query, timeout, port)) for port in ports))
        write('postgres-version.log', ''.join(sql('select version(); show server_encoding; show timezone;', port=port) for port in ports))
        names = lambda port: sql('select datname from pg_database order by datname', port=port).split()
        for port in ports:
            unknown = set(names(port)) - {'postgres', 'template0', 'template1'}
            if unknown:
                raise ValueError('A new disposable server is required; nothing was changed. Port ' + port + ' already has: ' + ', '.join(sorted(unknown)))
        # initdb gives every cluster its own identifier. Two ports of one cluster would not isolate anything.
        clusters = {port: sql('select system_identifier from pg_control_system()', port=port).strip() for port in ports}
        if not all(re.fullmatch('[0-9]+', identifier) for identifier in clusters.values()) or len(set(clusters.values())) != len(ports):
            raise ValueError('Every port must be a cluster of its own; nothing was changed. Identifiers: ' + json.dumps(clusters))
        # The mark (run, cluster, OID) proves which databases this run created; PostgresTestAccounts.java removes no database without it.
        env['SIS_TEST_RUN_ID'] = secrets.token_hex(16)
        env['SIS_TEST_CLUSTERS'] = ','.join(port + '=' + identifier for port, identifier in clusters.items())
        env['SIS_TEST_DATABASES'] = ','.join(databases)
        for database, port in zip(databases, ports):
            sql("CREATE DATABASE " + database + " ENCODING 'UTF8' TEMPLATE template0", port=port)
            oid = sql("select oid from pg_database where datname='" + database + "'", port=port).strip()
            sql("COMMENT ON DATABASE " + database + " IS 'sis-test-run " + ' '.join((env['SIS_TEST_RUN_ID'], clusters[port], oid)) + "'", port=port)
        server = 'jdbc:postgresql://127.0.0.1:' + env['PGPORT']
        jdbc = lambda database: 'jdbc:postgresql://127.0.0.1:' + ports[databases.index(database)] + '/' + database
        suite_prefix = definition.get('suite_database_prefix')
        def suite_databases():
            return [name for name in names(env['PGPORT']) if re.fullmatch(re.escape(suite_prefix) + '[0-9a-f]{32}', name)]
        if suite_prefix:
            env.update(SIS_DEMO_TEST_DISPOSABLE='yes', SIS_DEMO_TEST_SERVER=server,
                       SIS_DEMO_TEST_USER=env['PGUSER'], SIS_DEMO_TEST_PASSWORD=env['PGPASSWORD'])
            env.pop('SPRING_DATASOURCE_URL', None)
        else:
            env['SPRING_DATASOURCE_URL'] = jdbc(databases[0])
            passwords = {name: secrets.token_hex(24) for name in ('SIS_APP_RUNTIME_PASSWORD', 'SIS_MIGRATION_PASSWORD')}
            sensitive.extend(passwords.values())
            for database, port in zip(databases, ports):
                provision(database, port, passwords)
            # Suites seed through the disposable superuser; Flyway always uses the migration login.
            env.update(SIS_APP_RUNTIME_PASSWORD=passwords['SIS_APP_RUNTIME_PASSWORD'], SPRING_FLYWAY_USER='sis_s404_migrator',
                       SPRING_FLYWAY_PASSWORD=passwords['SIS_MIGRATION_PASSWORD'],
                       SPRING_FLYWAY_INITSQLS_0='SET ROLE sis_s404_schema_owner')
        env.update(SPRING_DATASOURCE_USERNAME=env['PGUSER'], SPRING_DATASOURCE_PASSWORD=env['PGPASSWORD'],
                   SIS_STUDENT_PERSISTENCE_DISPOSABLE='yes',
                   SIS_COURSE_PERSISTENCE_DISPOSABLE='yes', SIS_APPLICATION_PERSISTENCE_DISPOSABLE='yes', SIS_AUTH_ENABLED='false')
        env.pop('SPRING_PROFILES_ACTIVE', None)
        # Integration sources explicitly activate postgres; do not force it onto default-profile Surefire.
        for variable, database in zip(definition['url_variables'], databases):
            if variable:
                env[variable] = jdbc(database)
        if profile in ('http-persistence-it', 'runtime-persistence-it', 'grade-persistence-it', 'database-accounts-persistence-it'):
            env['SIS_AUTH_JWT_SECRET_BASE64'] = base64.b64encode(secrets.token_bytes(32)).decode()
            sensitive.append(env['SIS_AUTH_JWT_SECRET_BASE64'])
        servers = {database: port for database, port in zip(databases, ports)}
        write('database-inventory.json', json.dumps({'databases': databases, 'server_ports': servers, 'clusters': clusters}, indent=2))
        java = subprocess.run(['java', '-version'], capture_output=True, text=True)
        write('java-version.log', java.stdout + java.stderr)
        if java.returncode or not re.search(r'version "21(?:[.\"])', java.stdout + java.stderr):
            raise ValueError('JDK21 is required')
        version = subprocess.run(['bash', './mvnw', '-version'], cwd=root / 'backend', env=env, capture_output=True, text=True)
        write('maven-version.log', version.stdout + version.stderr)
        if version.returncode:
            raise ValueError('Maven Wrapper version probe failed')
        started = time.time()
        command = ['bash', './mvnw', '-B', '-ntp', '-Dstyle.color=never', '-P' + profile,
                   '-DskipTests=false', '-DskipITs=false', '-Dmaven.test.skip=false', '-Dmaven.test.failure.ignore=false', 'clean', 'verify']
        completed = subprocess.run(command, cwd=root / 'backend', env=env, capture_output=True, text=True)
        write('build.log', completed.stdout + completed.stderr)
        result['maven_exit'] = completed.returncode
        result['counts'] = verify_reports(root / 'backend/target/failsafe-reports', definition['classes'], started,definition.get('testcases'))
        if completed.returncode:
            raise ValueError('Maven build/Failsafe verify failed')
        if suite_prefix:
            databases = suite_databases()
            if len(databases) != definition['expected']:
                raise ValueError('Every suite case must create exactly one fresh database')
        # Cases that need a new database each remove the earlier ones of this run and leave the Flyway history of each in a file.
        remaining = {name for port in ports for name in names(port)}
        kept = {path.stem: path.read_text(encoding='utf-8') for path in sorted((root / 'backend/target/database-history').glob('*.log'))}
        removed = {name: history for name, history in kept.items() if name not in remaining}
        write('database-inventory.json', json.dumps({'databases': databases, 'server_ports': servers, 'clusters': clusters, 'removed_by_this_run': sorted(removed)}, indent=2))
        for database in databases:
            history = removed.get(database)
            if history is None:
                history = sql('select version,script,checksum,success from flyway_schema_history order by installed_rank',
                              port=servers.get(database), database=database)
            if database in removed and not history.strip():
                raise ValueError('No Flyway history was kept for the removed database ' + database)
            write(database + '-migrations.log', history)
        result['status'] = 'PASS'
    except Exception as error:
        result['error'] = sanitize(str(error), sensitive, root)
    finally:
        errors = root / 'backend/target/grade-http-error-examples.json'
        if profile == 'grade-persistence-it' and errors.is_file():
            write('grade-http-error-examples.json', errors.read_text(encoding='utf-8'))
        for folder in ('surefire-reports', 'failsafe-reports', 'http-contract-reports', 'http-contract-guard-reports', 'mvp-contract-reports'):
            for path in (root / 'backend/target' / folder).glob('*'):
                if path.is_file() and path.suffix in ('.xml', '.txt'):
                    write(folder + '-' + path.name, path.read_text(encoding='utf-8', errors='replace'))
        write('result.json', json.dumps(result, indent=2))
        (out / 'SHA256SUMS').write_text(''.join(hashlib.sha256(path.read_bytes()).hexdigest() + '  ' + path.name + '\n'
                                             for path in sorted(out.iterdir()) if path.is_file() and path.name != 'SHA256SUMS'), encoding='utf-8')
    return 0 if result['status'] == 'PASS' else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--print-matrix', action='store_true')
    parser.add_argument('--require-results', action='store_true')
    parser.add_argument('--profile')
    parser.add_argument('--confirm-disposable', choices=['CREATE_NEW_ONLY'])
    args = parser.parse_args()
    if args.require_results:
        require_results({name: os.environ.get(name.upper() + '_RESULT') for name in ('backend', 'frontend', 'inventory', 'postgres')})
        return 0
    root = Path.cwd()
    selected = inventory(root)
    if args.print_matrix:
        print(json.dumps({'profile': selected['profiles']}, separators=(',', ':')))
        return 0
    if args.profile not in selected['profiles'] or args.confirm_disposable != 'CREATE_NEW_ONLY':
        parser.error('An applicable explicitly declared profile and CREATE_NEW_ONLY confirmation are required')
    out = root / 'ci-postgres-artifacts'
    out.mkdir(exist_ok=False)  # Never overwrite earlier evidence or reset a database.
    return execute(root, args.profile, selected['definitions'][args.profile], out, os.environ.copy())


if __name__ == '__main__':
    raise SystemExit(main())
