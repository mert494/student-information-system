import { existsSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { defineConfig } from '@playwright/test';

// S4-06-A / #64: provisional runner feasibility, not SIS product E2E acceptance.
const runId = process.env.SIS_E2E_RUN_ID;
if (!runId || !/^[a-z0-9][a-z0-9-]{0,63}$/.test(runId)) {
  throw new Error('Set SIS_E2E_RUN_ID to a fresh lowercase alphanumeric/hyphen evidence ID');
}
const negative = process.env.SIS_E2E_NEGATIVE_CONTROL;
if (negative !== undefined && negative !== 'ASSERTION_FAILURE') {
  throw new Error('Unknown synthetic negative control');
}
const evidence = path.join(fileURLToPath(new URL('../_local/s4-06/', import.meta.url)), runId);
// Workers deserialize this config after reporters have created the directory.
if (process.env.TEST_WORKER_INDEX === undefined && existsSync(evidence)) {
  throw new Error('Evidence directory already exists; choose a fresh SIS_E2E_RUN_ID');
}

export default defineConfig({
  testDir: './e2e/harness',
  testMatch: 'runner.spec.ts',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  forbidOnly: true,
  timeout: 15_000,
  expect: { timeout: 5_000 },
  globalTimeout: 90_000,
  outputDir: path.join(evidence, 'test-results'),
  reporter: [
    ['list'],
    ['junit', { outputFile: path.join(evidence, 'junit.xml') }],
    ['json', { outputFile: path.join(evidence, 'results.json') }],
    ['html', { outputFolder: path.join(evidence, 'html'), open: 'never' }],
  ],
  projects: [{ name: 'synthetic-chromium', use: { browserName: 'chromium' } }],
  use: {
    headless: true,
    serviceWorkers: 'block',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    video: 'off',
  },
});
