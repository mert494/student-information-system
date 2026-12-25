import { spawnSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { readFileSync, realpathSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

// Test-only state control: no product endpoint, external JDBC target or operational resource.
export function ownedGradeFixture() {
  const root = realpathSync.native(fileURLToPath(new URL('../../../', import.meta.url)));
  const directory = process.env.SIS_PRODUCT_E2E_RUN_DIR!;
  const manifest = JSON.parse(readFileSync(path.join(directory, 'run.json'), 'utf8'));
  function check(ok: unknown, message: string): asserts ok { if (!ok) throw new Error(message); }
  check(process.env.SIS_GRADE_E2E_DISPOSABLE === 'CREATE_NEW_ONLY' && manifest.kind === 'product-grade-synthetic-fixture', 'Owned Grade fixture required');
  check(/^[a-z0-9][a-z0-9-]{0,39}$/.test(manifest.runId) && /^[a-f0-9]{64}$/.test(manifest.containerId), 'Invalid fixture identity');
  check(path.resolve(directory) === path.join(root, '_local/product-e2e', manifest.runId), 'Foreign fixture directory');
  check(manifest.database === `sis_grade_e2e_${manifest.runId.replaceAll('-', '_')}`, 'Foreign fixture database');
  const image = 'postgres:18.7@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328';
  function command(args: string[], input?: string) {
    const result = spawnSync('docker', args, { input, encoding: 'utf8', windowsHide: true });
    check(!result.error && result.status === 0, 'Owned fixture command failed');
    return result.stdout.trim();
  }
  const inspected = JSON.parse(command(['inspect', manifest.containerId]))[0];
  check(inspected.Id === manifest.containerId && inspected.Config.Labels['sis.grade.e2e.run'] === manifest.runId, 'Foreign container');
  check(inspected.Config.Image === image && manifest.image === image, 'Unpinned fixture image');
  check(Object.hasOwn(inspected.HostConfig.Tmpfs, '/var/lib/postgresql') && inspected.Mounts.length === 0, 'Disposable tmpfs fixture required');
  const sql = (input: string) => command(['exec', '-i', manifest.containerId, 'psql', '-X', '-q', '-v', 'ON_ERROR_STOP=1', '-U', 'postgres', '-d', manifest.database, '-At'], input);
  const snapshot = () => createHash('sha256').update(sql(`select jsonb_build_object(
    'grades',(select coalesce(jsonb_agg(to_jsonb(g) order by id),'[]') from grade g),
    'audits',(select coalesce(jsonb_agg(to_jsonb(a) order by id),'[]') from grade_audit a));`)).digest('hex');
  const writeProof = (proof: Record<string, unknown>) => writeFileSync(path.join(directory, 'inactive-proof.json'), JSON.stringify({
    schemaVersion: 1, runId: manifest.runId, invocationId: manifest.invocationId, headSha: manifest.headSha,
    sourceDigest: manifest.sourceDigest, ...proof,
  }, null, 2), { flag: 'wx' });
  return { sql, snapshot, writeProof };
}
