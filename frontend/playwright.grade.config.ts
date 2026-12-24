import { defineConfig } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
const baseURL = process.env.SIS_GRADE_E2E_BASE_URL;
const directory = process.env.SIS_PRODUCT_E2E_RUN_DIR;
if (!directory || !baseURL || !/^http:\/\/127\.0\.0\.1:[0-9]+$/.test(baseURL) || process.env.SIS_GRADE_E2E_DISPOSABLE !== 'CREATE_NEW_ONLY') throw new Error('Use isolated Grade runner');
const manifest = JSON.parse(readFileSync(path.join(directory, 'run.json'), 'utf8'));
if (manifest.kind !== 'product-grade-synthetic-fixture') throw new Error('Grade fixture required');
export default defineConfig({ testDir: './e2e/grade', testMatch: 'grade-product.spec.ts', workers: 1, retries: 0, repeatEach: 1,
  forbidOnly: true, timeout: 45000, globalTimeout: 240000,
  metadata: { runId: manifest.runId, invocationId: manifest.invocationId, headSha: manifest.headSha, sourceDigest: manifest.sourceDigest },
  reporter: [['list'], ['junit', { outputFile: path.join(directory, 'junit.xml') }], ['json', { outputFile: path.join(directory, 'results.json') }],
    [fileURLToPath(new URL('../scripts/product_execution_reporter.mjs', import.meta.url))]],
  outputDir: path.join(directory, 'test-results'), projects: [{ name: 'product-grade-chromium', use: { browserName: 'chromium' } }],
  use: { baseURL, headless: true, serviceWorkers: 'block', trace: 'off', video: 'off', screenshot: 'off' }
});
