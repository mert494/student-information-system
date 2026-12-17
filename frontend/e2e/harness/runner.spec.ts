import { expect, test } from '@playwright/test';

// Issue #64. Deliberately synthetic: no SIS routes, credentials, fixtures or DB.
test('synthetic runner interaction; not product E2E', async ({ page }) => {
  test.info().annotations.push({
    type: 'scope',
    description: 'S4-06-A feasibility only; synthetic HTML, not SIS acceptance',
  });
  const requests: string[] = [];
  await page.route('**/*', async (route) => {
    requests.push(route.request().url());
    await route.abort();
  });
  await page.setContent(`<!doctype html>
    <html lang="en"><head><title>Synthetic runner fixture</title></head>
    <body><main><h1>Synthetic runner fixture</h1>
    <button type="button" onclick="document.getElementById('count').textContent='1'">Increment</button>
    <output id="count" aria-label="Count" aria-live="polite">0</output>
    </main></body></html>`);
  await expect(page.getByRole('heading', { name: 'Synthetic runner fixture' })).toBeVisible();
  await page.getByRole('button', { name: 'Increment', exact: true }).click();
  // Explicit opt-in exercises an actual assertion failure; never invert its result.
  const expected = process.env.SIS_E2E_NEGATIVE_CONTROL === 'ASSERTION_FAILURE' ? '2' : '1';
  await expect(page.getByLabel('Count', { exact: true })).toHaveText(expected);
  expect(requests).toEqual([]);
});
