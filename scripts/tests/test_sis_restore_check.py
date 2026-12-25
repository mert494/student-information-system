"""S4-14, #65: the restore gate must refuse anything it cannot prove. No server is used here; the real restores are in the S4-14 plan."""
import contextlib
import hashlib
import importlib.util
import io
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

TOOLS = Path(__file__).resolve().parents[2] / 'docs/sprint4/tools'
SPEC = importlib.util.spec_from_file_location('sis_restore_check', TOOLS / 'sis_restore_check.py')
gate = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(gate)
VERIFIER = 'TRUSTED_MANIFEST_SHA256 = "%s"\n'


class RestoreGateTests(unittest.TestCase):
    def checkout(self, manifest=b'trusted\n', adjacent=None, pinned=None):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        root, digest = Path(temporary.name), hashlib.sha256(b'trusted\n').hexdigest()
        files = {name: b'x' for name in gate.PINNED}
        files[gate.VERIFIER] = (VERIFIER % digest).encode()
        for name, content in {**files, gate.MANIFEST: manifest}.items():
            (root / name).parent.mkdir(parents=True, exist_ok=True)
            (root / name).write_bytes(content)
        (root / gate.MANIFEST).with_suffix('.sha256').write_text((adjacent or digest) + '\n', encoding='ascii')
        pins = patch.object(gate, 'PINNED', {name: hashlib.sha256(content).hexdigest() for name, content in files.items()})
        pins.start()
        self.addCleanup(pins.stop)
        return root

    def test_reviewed_files_are_accepted(self):
        self.assertEqual('trusted\n', gate.sources(self.checkout())[2])

    def test_changed_or_missing_file_is_refused_before_it_is_used(self):
        for name in gate.PINNED:
            root = self.checkout()
            with self.subTest(name=name):
                (root / name).write_bytes(b'raise SystemExit("must never run")\n')
                with self.assertRaisesRegex(ValueError, 'not the reviewed version'):
                    gate.sources(root)
                (root / name).unlink()
                with self.assertRaises(OSError):
                    gate.sources(root)

    def test_manifest_and_adjacent_checksum_cannot_be_changed_together(self):
        for manifest, adjacent in ((b'weaker\n', hashlib.sha256(b'weaker\n').hexdigest()), (b'weaker\n', None), (b'trusted\n', '0' * 64)):
            with self.subTest(manifest=manifest, adjacent=adjacent), self.assertRaisesRegex(ValueError, 'not the one that the verifier pins'):
                gate.sources(self.checkout(manifest, adjacent))

    def test_failure_gives_exit_code_1_and_wrong_use_gives_2(self):
        with contextlib.redirect_stderr(io.StringIO()) as errors:
            with patch.object(gate, 'sources', side_effect=ValueError('synthetic')):
                self.assertEqual(1, gate.main(['sources']))
                self.assertEqual(1, gate.main(['database', 'container', 'sis_restore_x', 'sis.dump']))
            for arguments in ([], ['database'], ['sources', 'extra'], ['other']):
                self.assertEqual(2, gate.main(arguments))
        self.assertIn('trusted check failed: ValueError: synthetic', errors.getvalue())

    def test_queries_are_read_from_the_java_source(self):
        code = ('String scope=" n.x "; collect(jdbc,rows,"schema", "select \\"char\\""); collect(jdbc,rows,"column","""\n   select 1\n   where\n   """+scope);\n'
                'collect(jdbc,rows,"role-setting","("+scope+") or y");')
        self.assertEqual([('schema', 'select "char"'), ('column', '   select 1\n   where\n    n.x '), ('role-setting', '( n.x ) or y')], gate.metadata_queries(code))
        for broken in ('collect(jdbc,rows,"a",other)', 'collect(jdbc,rows,"a",method("x"))', 'collect(jdbc,rows,"a",-1)'):
            with self.subTest(broken=broken), self.assertRaises((KeyError, ValueError)):
                gate.metadata_queries(broken)
        with self.assertRaisesRegex(ValueError, 'exactly one'):
            gate.string_at('String a="1"; String a="2";', 'String a=')

    def test_reference_tables_come_from_the_manifest_only(self):
        rows = [('column', ['public', 'grade', 2, 'value', 'numeric', True, '', '', None, None, None]),
                ('column', ['public', 'grade', 1, 'code', 'text', True, '', '', None, 'pg_catalog', 'C']),
                ('column', ['public', 'other', 1, 'id', 'bigint', True, '', '', None, None, None]),
                ('constraint', ['public', 'grade', 'positive', 'c', True, 'CHECK ((value > 0))']),
                ('constraint', ['public', 'other', 'other_pkey', 'p', True, 'PRIMARY KEY (id)'])]
        manifest = ''.join(f'{kind}\t{json.dumps(row)}\n' for kind, row in rows)
        script, checks = gate.reference_tables('header\n' + manifest)
        self.assertEqual({('grade', 'positive'): 'CHECK ((value > 0))'}, checks)
        self.assertEqual(['begin;', 'create temporary table "grade" ("code" text collate "pg_catalog"."C", "value" numeric);',
                          'alter table pg_temp."grade" add constraint "positive" CHECK ((value > 0));'], script.splitlines())
        with self.assertRaisesRegex(ValueError, 'have a gap'):
            gate.reference_tables(manifest.replace('"grade", 2', '"grade", 3'))

    def test_locale_comes_from_the_dump(self):
        start = "--\nCREATE DATABASE sis WITH TEMPLATE = template0 ENCODING = 'UTF8' LOCALE_PROVIDER = "
        self.assertEqual({'datcollate': 'en_US.utf8', 'datctype': 'en_US.utf8', 'provider': 'c', 'locale': None},
                         gate.dump_locale(start + "libc LOCALE = 'en_US.utf8';\n"))
        self.assertEqual({'datcollate': 'C', 'datctype': 'Turkish_Turkey.1254', 'provider': 'i', 'locale': 'tr-TR'},
                         gate.dump_locale(start + "icu LC_COLLATE = 'C' LC_CTYPE = 'Turkish_Turkey.1254' ICU_LOCALE = 'tr-TR';\n"))
        for unknown in ('', start + "other LOCALE = 'C';\n", start + 'libc;\n'):
            with self.subTest(unknown=unknown), self.assertRaises((AttributeError, KeyError)):
                gate.dump_locale(unknown)

    def test_differences_name_the_lines_but_not_the_check_texts(self):
        text = '\n'.join(gate.differences('role\t["a"]\nconstraint\t["x"]\n', 'role\t["a"]\nrole\t["b"]\nconstraint\t["y"]\n'))
        self.assertEqual('  only in the restored database: role\t["b"]', text)


if __name__ == '__main__':
    unittest.main()
