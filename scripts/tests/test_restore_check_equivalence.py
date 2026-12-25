"""#65. Counterexamples for the independent, closed typed-tree proof fragment."""
import copy,json,sys,unittest,itertools,hashlib,tempfile
from unittest.mock import patch
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
import restore_check_equivalence as verifier
from restore_check_equivalence import equivalent,normal,parse,Unproven
FIXTURE=json.loads((Path(__file__).parent/'fixtures/restore_check_nodes.json').read_text())
class RestoreCheckProofTests(unittest.TestCase):
 def version_capture(self,windows=True):
  version='18.7' if windows else '18.7 (Debian 18.7-1.pgdg13+1)'
  platform='x86_64-windows, compiled by msvc-19.44.35229, 64-bit' if windows else 'x86_64-pc-linux-gnu, compiled by gcc (Debian) 14.2.0, 64-bit'
  return {'serverVersion':version,'serverVersionNumber':'180007','serverIdentity':'PostgreSQL '+version+' on '+platform}
 def test_exact_windows_and_pinned_linux_release_contexts(self):
  for windows in [True,False]:verifier.validate_server_version(self.version_capture(windows))
 def test_lookalike_or_different_display_versions_are_rejected(self):
  for version in ['18.6','18.8','18.70','18.7.1','18.7rc1','18.7 ','18.7\n','18.7 (unknown build)']:
   cap=self.version_capture();cap['serverVersion']=version
   with self.subTest(version=version),self.assertRaises(Unproven):verifier.validate_server_version(cap)
 def test_numeric_release_is_mandatory_and_must_agree(self):
  for version in ['180006','180008','180070',180007,None]:
   cap=self.version_capture();cap['serverVersionNumber']=version
   with self.subTest(version=version),self.assertRaises(Unproven):verifier.validate_server_version(cap)
  cap=self.version_capture();del cap['serverVersionNumber']
  with self.assertRaises(KeyError):verifier.validate_server_version(cap)
 def test_build_identity_and_supported_platform_are_required(self):
  for identity in ['PostgreSQL 18.6 on x86_64-windows, compiled by msvc-19.44.35229, 64-bit',
    'PostgreSQL 18.7 on x86_64-apple-darwin, compiled by clang, 64-bit',
    'PostgreSQL 18.7 on x86_64-windows, compiled by msvc-19.44.35229, 64-bit\n']:
   cap=self.version_capture();cap['serverIdentity']=identity
   with self.subTest(identity=identity),self.assertRaises(Unproven):verifier.validate_server_version(cap)
 def test_manifest_and_adjacent_checksum_tampering_cannot_replace_trust_anchor(self):
  original=(verifier.ROOT/'backend/src/main/resources/demo-admin/security-metadata-v2.txt').read_bytes()
  changed=original.replace(b'sis-pg18-security-metadata-v2',b'sis-pg18-security-metadata-v3',1)
  self.assertNotEqual(original,changed)
  with tempfile.TemporaryDirectory() as directory:
   manifest=Path(directory)/'backend/src/main/resources/demo-admin/security-metadata-v2.txt'
   manifest.parent.mkdir(parents=True);manifest.write_bytes(changed)
   manifest.with_suffix('.sha256').write_text(hashlib.sha256(changed).hexdigest(),encoding='ascii')
   with patch.object(verifier,'ROOT',Path(directory)):
    with self.assertRaisesRegex(Unproven,'trusted source manifest digest mismatch'):
     verifier.review({'sourceMetadata':changed.decode()})
 def test_checksum_alone_cannot_override_pinned_anchor(self):
  original=(verifier.ROOT/'backend/src/main/resources/demo-admin/security-metadata-v2.txt').read_bytes()
  with tempfile.TemporaryDirectory() as directory:
   manifest=Path(directory)/'backend/src/main/resources/demo-admin/security-metadata-v2.txt'
   manifest.parent.mkdir(parents=True);manifest.write_bytes(original)
   manifest.with_suffix('.sha256').write_text('0'*64,encoding='ascii')
   with patch.object(verifier,'ROOT',Path(directory)):
    with self.assertRaisesRegex(Unproven,'adjacent checksum differs from pinned trust anchor'):verifier.review({})
 def pair(self,name='grade_draft_value_check'):return FIXTURE[name]['source'],FIXTURE[name]['restored']
 def rejected(self,a,b):
  with self.assertRaises(Unproven):equivalent(a,b)
 def test_and_association_preserves_all_twenty_seven_three_valued_cases(self):
  def sql_and(a,b):return False if a is False or b is False else None if a is None or b is None else True
  for a,b,c in itertools.product([False,None,True],repeat=3):self.assertIs(sql_and(sql_and(a,b),c),sql_and(a,sql_and(b,c)))
 def test_actual_array_and_numeric_and_nullable_pairs(self):
  for row in FIXTURE.values():
   with self.subTest():self.assertTrue(equivalent(row['source'],row['restored']))
 def test_changed_upper_bound_is_not_equivalent(self):
  a,b=self.pair();self.assertIn('[ 100 0',b);self.rejected(a,b.replace('[ 100 0','[ 99 0',1))
 def test_changed_enum_literal_is_not_equivalent(self):
  a,b=self.pair('ck_account_role');self.assertIn('65 68 77 73 78',b);self.rejected(a,b.replace('65 68 77 73 78','88 68 77 73 78',1))
 def test_and_cannot_become_or(self):
  a,b=self.pair();self.rejected(a,b.replace(':boolop and',':boolop or',1))
 def test_comparison_direction_cannot_change(self):
  a,b=self.pair();self.rejected(a,b.replace(':opno 1757',':opno 1755',1))
 def test_null_acceptance_branch_cannot_change(self):
  a,b=self.pair('grade_audit_old_status_check');self.assertIn(':nulltesttype 0',b);self.rejected(a,b.replace(':nulltesttype 0',':nulltesttype 1',1))
 def test_collation_cannot_change(self):
  a,b=self.pair('ck_account_role');self.rejected(a,b.replace(':resultcollid 100',':resultcollid 200',1))
 def test_typmod_narrowing_is_not_an_allowed_array_cast(self):
  a,b=self.pair('ck_account_role');self.rejected(b,a.replace(':resulttypmod -1',':resulttypmod 8',1))
 def test_unknown_function_is_unproven(self):
  a,b=self.pair();self.rejected(a,b.replace(':funcid 1740',':funcid 999999',1))
 def test_unknown_node_is_unproven(self):self.rejected(*["{COALESCEEXPR :args ()}"]*2)
 def test_unknown_field_is_unproven(self):
  a,b=self.pair();self.rejected(a,b[:-1]+' :unknown_semantics true}')
 def test_duplicate_field_cannot_override_binding(self):
  with self.assertRaises(Unproven):parse('{VAR :varno 1 :varno 2}')
 def test_trailing_and_truncated_input_are_not_ignored(self):
  a,b=self.pair()
  for bad in [b+' junk',b[:-1]]:
   with self.subTest():self.rejected(a,bad)
 def test_array_conversion_is_not_generalized_to_other_types(self):
  a,b=self.pair('ck_account_role');self.rejected(b,a.replace(':resulttype 1009',':resulttype 1007',1))
if __name__=='__main__':unittest.main()
