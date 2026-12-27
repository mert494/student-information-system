"""Read-only check of a restored SIS database against the trusted manifest (S4-14, #65). sis_backup.sh restore calls it.

  sis_restore_check.py sources                                 only checks the pinned files
  sis_restore_check.py database <container> <database> <dump>  checks one restored database

The proof and its SQL come from #113 and are used unchanged from a checkout, by default the one that holds this file.
Set SIS_RESTORE_CHECK_ROOT while they are on another branch. A file that differs from the reviewed version is refused.
The trusted side is the source-controlled manifest, never the backup: a CHECK that was weakened before the backup fails.
The restored database is only read. Every problem, also a check that cannot run, ends with exit code 1.
A database that passes is still not a provisioning target.
"""
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import subprocess
import sys
import types

ROOT = Path(os.environ.get('SIS_RESTORE_CHECK_ROOT') or Path(__file__).resolve().parents[3])
VERIFIER = 'scripts/restore_check_equivalence.py'
CAPTURE = 'backend/src/test/java/com/example/sis/operator/RestoreEquivalenceCapture.java'
METADATA = 'backend/src/main/java/com/example/sis/operator/DemoAdminMetadata.java'
SECURITY = 'backend/src/main/java/com/example/sis/operator/DemoAdminSecurityMetadata.java'
MANIFEST = 'backend/src/main/resources/demo-admin/security-metadata-v2.txt'
# SHA-256 of the files at #113 5d9f7ddf31df9dcf8ec38a42395f84493986cc91, approved by Arda in #113 issuecomment-8073589307.
# The verifier pins the digest of the manifest itself. A new version needs a new review, then a new value here.
PINNED = {
    VERIFIER: '6c7bad94a42502e8f5c2e2c624d4ce9dd0b54ffbf37d0e98e3d7480d14f52d9b',
    CAPTURE: 'bf33daefda6e22397c63441d6874f29791d1c2803dc950e5c70f0dd523d618fa',
    METADATA: 'a69cc3cce26d2d7cd8909477046dbc4d1b1e7c7a5f7b9eebd505dbf81462a689',
    SECURITY: '457be7a25c4b3d7bf635e8920020842b7d974f230524cb2c1220158fc0962809'}
JAVA_PART = re.compile(r'\s*(?:"""\n(.*?)"""|"((?:[^"\\]|\\")*)"|(\w+))\s*', re.S)
CONNECT = 'export PGPASSWORD=$POSTGRES_PASSWORD PGHOST=127.0.0.1 PGUSER=$POSTGRES_USER; exec "$@"'  # the password stays in the container


def sources(root=ROOT):
    """The reviewed files, checked before anything is used from them."""
    text = {}
    for name, expected in PINNED.items():
        content = (root / name).read_bytes()
        if hashlib.sha256(content).hexdigest() != expected:
            raise ValueError(f'{name} is not the reviewed version (line endings must be LF)')
        text[name] = content.decode('utf-8')
    verifier = types.ModuleType('restore_check_equivalence')
    verifier.__file__ = str((root / VERIFIER).resolve())  # it reads the manifest of the same checkout
    exec(compile(text[VERIFIER], verifier.__file__, 'exec'), verifier.__dict__)
    trusted = (root / MANIFEST).read_bytes()
    adjacent = (root / MANIFEST).with_suffix('.sha256').read_text(encoding='ascii').strip()
    if not hashlib.sha256(trusted).hexdigest() == adjacent == verifier.TRUSTED_MANIFEST_SHA256:
        raise ValueError('the manifest is not the one that the verifier pins')
    return text, verifier, trusted.decode('utf-8')


def java_string(code, start, names=None):
    """The value of a Java string expression: literals, text blocks and known names joined with +."""
    value = ''
    while True:
        part = JAVA_PART.match(code, start)
        if not part:
            raise ValueError('unsupported Java string expression')
        block, literal, name = part.groups()
        value += block if block is not None else literal.replace('\\"', '"') if literal is not None else (names or {})[name]
        start = part.end()
        if code[start] != '+':
            return value
        start += 1


def string_at(code, marker, text=''):
    """The string that follows the marker and starts with the given text. Both must be there exactly once."""
    if code.count(marker + text) != 1:
        raise ValueError(f'expected exactly one {marker + text!r}')
    return java_string(code, code.index(marker + text) + len(marker))


def metadata_queries(code):
    """The (kind, SQL) list of a canonical() method, in its order."""
    names, queries = {}, []
    for call in re.finditer(r'String scope=|collect\(jdbc,rows,"([a-z-]+)",', code):
        value = java_string(code, call.end(), names)
        if call.group(1):
            queries.append((call.group(1), value))
        else:
            names['scope'] = value
    return queries


def run(container, command, options='', **streams):
    result = subprocess.run(['docker', 'exec', '-i', '-e', f'PGOPTIONS={options}', container, 'bash', '-c', CONNECT, '_', *command],
                            capture_output=True, **streams)
    if result.returncode:
        raise ValueError(f'{command[0]} failed: ' + result.stderr.decode('utf-8', 'replace').strip()[:500])
    return result.stdout.decode('utf-8')


def query(container, database, opening, queries, options=''):
    """Runs the queries in one transaction, always rolled back. Returns the rows of each query."""
    mark = '#' + secrets.token_hex(8)
    script = opening + ''.join(f'\\echo {mark}\n{sql}\n;\n' for sql in queries) + 'rollback;\n'
    output = run(container, ['psql', '-XAtq', '-v', 'ON_ERROR_STOP=1', '-d', database], options, input=script.encode('utf-8'))
    parts = [part.splitlines() for part in output.split(mark + '\n')[1:]]
    if len(parts) != len(queries):
        raise ValueError('incomplete answer from PostgreSQL')
    return parts


def reference_tables(trusted):
    """SQL that rebuilds the public tables with a CHECK from the manifest as temporary tables, and the trusted CHECK texts."""
    columns, checks = {}, {}
    for line in trusted.splitlines():
        kind, _, value = line.partition('\t')
        if kind not in ('column', 'constraint'):
            continue
        row = json.loads(value)
        if row[0] == 'public' and kind == 'column':
            columns.setdefault(row[1], {})[row[2]] = row
        elif row[0] == 'public' and row[3] == 'c':
            checks[row[1], row[2]] = row[5]
    name = lambda value: '"' + value.replace('"', '""') + '"'
    script = 'begin;\n'
    for table in sorted({table for table, _ in checks}):
        found = columns[table]
        if sorted(found) != list(range(1, len(found) + 1)):
            raise ValueError(f'the column numbers of {table} have a gap')
        fields = [f'{name(row[3])} {row[4]}' + (f' collate {name(row[9])}.{name(row[10])}' if row[10] else '') for _, row in sorted(found.items())]
        script += f'create temporary table {name(table)} ({", ".join(fields)});\n'
    for (table, constraint), definition in checks.items():
        script += f'alter table pg_temp.{name(table)} add constraint {name(constraint)} {definition};\n'
    return script, checks


def trusted_checks(container, trusted, checks_sql):
    """The CHECKs of the manifest as this PostgreSQL parses them. Uses the maintenance database, not the restored one."""
    script, checks = reference_tables(trusted)
    public = "n.nspname='public'"
    if checks_sql.count(public) != 1:
        raise ValueError('unexpected CHECK query')
    rows = json.loads(query(container, 'postgres', script, [checks_sql.replace(public, 'n.oid=pg_my_temp_schema()')])[0][0])
    for row in rows:  # the tree is the parsed manifest text, so the text that belongs to it is the one in the manifest
        row['definition'] = checks[row['table'], row['name']]
    return rows


def dump_locale(statements):
    """The locale of the backed up database, from the CREATE DATABASE statement that pg_dump stores in every archive."""
    statement = re.search(r'^CREATE DATABASE .*;$', statements, re.M).group()
    found = {key: quoted.replace("''", "'") or word for key, quoted, word in re.findall(r"(\w+) = (?:'((?:[^']|'')*)'|(\w+))", statement)}
    provider = {'libc': 'c', 'icu': 'i', 'builtin': 'b'}[found['LOCALE_PROVIDER']]
    return {'datcollate': found.get('LC_COLLATE') or found['LOCALE'], 'datctype': found.get('LC_CTYPE') or found['LOCALE'],
            'provider': provider, 'locale': None if provider == 'c' else found.get('ICU_LOCALE') or found['BUILTIN_LOCALE']}


def capture(container, database, dump, text, trusted):
    """The input of the reviewed verifier: the manifest on one side, the restored database on the other."""
    java = text[CAPTURE]
    checks_sql = string_at(java, 'String checks=')
    plain, security = metadata_queries(text[METADATA]), metadata_queries(text[SECURITY])
    single = [string_at(text[SECURITY], 'if(jdbc.sql('), "select current_setting('server_version')", "select current_setting('server_version_num')",
              'select version()', string_at(java, 'String context='), string_at(java, 'jdbc.sql(', '"select jsonb_build_object(\'source\''), checks_sql]
    answers = query(container, database,
                    'begin isolation level repeatable read read only;\nset local search_path=pg_catalog,public,sis_technical;\n',
                    [sql for _, sql in plain + security] + single, '-c default_transaction_read_only=on')
    lines = ['sis-pg18-security-metadata-v2', 'sis-pg18-metadata-v1']
    for (kind, _), rows in zip(plain + security, answers):
        lines += [f'{kind}\t{row}' for row in sorted(rows)]
    foreign, version, number, identity, locale, cast, checks = (rows[0] for rows in answers[len(plain + security):])
    if foreign != 'f':
        raise ValueError('foreign servers or tables are outside the trusted schema')
    with open(dump, 'rb') as archive:
        statements = run(container, ['pg_restore', '--create', '--schema-only', '--file=-'], stdin=archive)
    return {'sourceMetadata': trusted, 'restoredMetadata': '\n'.join(lines) + '\n', 'serverVersion': version, 'serverVersionNumber': number,
            'serverIdentity': identity, 'sourceLocale': dump_locale(statements), 'restoredLocale': json.loads(locale),
            'varcharTextCast': json.loads(cast), 'sourceChecks': trusted_checks(container, trusted, checks_sql), 'restoredChecks': json.loads(checks)}


def differences(trusted, restored, limit=12):
    """Names, owners and privileges that differ, without the CHECK texts. Role passwords are never part of this metadata."""
    kept = [[line for line in text.splitlines() if not line.startswith('constraint\t')] for text in (trusted, restored)]
    lines = [f'  only in the manifest: {line}' for line in kept[0] if line not in kept[1]]
    lines += [f'  only in the restored database: {line}' for line in kept[1] if line not in kept[0]]
    return lines[:limit] + ([f'  and {len(lines) - limit} more'] if len(lines) > limit else [])


def main(arguments):
    if arguments[:1] not in (['sources'], ['database']) or len(arguments) != {'sources': 1, 'database': 4}[arguments[0]]:
        print(__doc__, file=sys.stderr)
        return 2
    try:
        text, verifier, trusted = sources()
        if arguments[0] == 'sources':
            return 0
        found = capture(*arguments[1:], text, trusted)
        try:
            result = verifier.review(found)
        except ValueError:
            print('\n'.join(differences(trusted, found['restoredMetadata'])), file=sys.stderr)
            raise
        if result['status'] != 'PROVEN_IN_SUPPORTED_FRAGMENT' or result['restoredTargetAccepted'] is not False:
            raise ValueError('unexpected answer from the verifier')
    except (OSError, ValueError, LookupError, TypeError, AttributeError) as error:
        print(f'trusted check failed: {type(error).__name__}: {error}', file=sys.stderr)
        return 1
    changed = sum(check['textChanged'] for check in result['checks'])
    print(f'OK trusted check database={arguments[2]} checks={len(result["checks"])} rewritten_texts={changed} manifest={result["sourceManifestSha256"][:12]}')
    return 0


if __name__ == '__main__':
    raise SystemExit(main(sys.argv[1:]))
