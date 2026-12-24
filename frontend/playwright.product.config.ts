import {readFileSync} from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {defineConfig} from '@playwright/test';

const directory=process.env.SIS_PRODUCT_E2E_RUN_DIR;
const baseURL=process.env.SIS_PRODUCT_E2E_BASE_URL;
if(!directory || !baseURL || !/^http:\/\/127\.0\.0\.1:[0-9]+$/.test(baseURL))throw new Error('Use the isolated product runner');
const manifest=JSON.parse(readFileSync(path.join(directory,'run.json'),'utf8'));
if(manifest.preflight?.accountCount!==0 || manifest.preflight?.sessionCount!==0)throw new Error('Anonymous fixture was not verified');
export default defineConfig({testDir:'./e2e/product',testMatch:'auth-anonymous.spec.ts',workers:1,retries:0,repeatEach:1,
  forbidOnly:true,timeout:30000,globalTimeout:90000,fullyParallel:false,
  metadata:{runId:manifest.runId,invocationId:manifest.invocationId,headSha:manifest.headSha},
  reporter:[['list'],['junit',{outputFile:path.join(directory,'junit.xml')}],['json',{outputFile:path.join(directory,'results.json')}],
    [fileURLToPath(new URL('../scripts/product_execution_reporter.mjs',import.meta.url))]],
  outputDir:path.join(directory,'test-results'),projects:[{name:'product-chromium',use:{browserName:'chromium'}}],
  use:{baseURL,headless:true,serviceWorkers:'block',trace:'off',video:'off',screenshot:'off'}});
