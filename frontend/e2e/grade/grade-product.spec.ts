import { test, expect, type Page } from '@playwright/test';
import { ownedGradeFixture } from './owned-fixture';

// #60/#64: production MvpApp, real HTTP/security, Argon2id and PostgreSQL. No fulfilled/mock responses.
const grade = '/api/v1/instructor/course-offerings/1/registrations/1/grade';
const password = process.env.SIS_GRADE_E2E_PASSWORD!;
async function login(page: Page, username: string) {
  await page.goto('/');
  await page.getByLabel('E-posta veya Kullanıcı Adı').fill(username);
  await page.getByLabel('Şifre', { exact: true }).fill(password);
  const response = page.waitForResponse(r => r.url().endsWith('/api/v1/auth/login') && r.request().method() === 'POST');
  await page.getByRole('button', { name: 'Giriş Yap', exact: true }).click();
  const result = await response; expect(result.status()).toBe(200);
  await expect(page.getByRole('heading', { name: 'Ana sayfa', exact: true })).toBeVisible();
  return (await result.json()).accessToken as string;
}
async function editor(page: Page) {
  const token = await login(page, 'e2e-instructor');
  await page.getByRole('button', { name: 'Not yönetimi', exact: true }).click();
  await page.getByRole('button', { name: 'E2E-001 — Synthetic Student', exact: true }).click();
  await expect(page.getByLabel('Not (0–100, en fazla 2 ondalık)')).toBeVisible();
  return token;
}
async function mutate(page: Page, button: string, method: string, status = 200) {
  const response = page.waitForResponse(r => r.url().includes(grade) && r.request().method() === method);
  await page.getByRole('button', { name: button, exact: true }).click();
  const result = await response; expect(result.status()).toBe(status); return result.json();
}
async function expectStudentValue(page: Page, value: string) {
  await expect(page.getByRole('cell', { name: value, exact: true })).toBeVisible();
  await expect(page.getByText('CORRECTION_PENDING')).toHaveCount(0);
  await expect(page.getByText('Düzeltme gerekçesi')).toHaveCount(0);
}
async function studentValue(page: Page, value: string) {
  await page.goto('/#/me/grades'); // full reload requires a real login; token is memory-only
  await login(page, 'e2e-student');
  await page.getByRole('button', { name: 'Notlarım', exact: true }).click();
  await expectStudentValue(page, value);
}
function trackGradeWrites(page: Page) {
  let writes = 0;
  page.on('request', request => {
    if (new URL(request.url()).pathname === grade && request.method() === 'PUT') writes++;
  });
  return () => writes;
}
async function reloadGrade(page: Page, value: number) {
  const response = page.waitForResponse(r => new URL(r.url()).pathname === grade && r.request().method() === 'GET');
  await page.getByRole('button', { name: 'Not kaydını yeniden yükle', exact: true }).click();
  const result = await response;
  expect(result.status()).toBe(200);
  expect((await result.json()).draftValue).toBe(value);
  await expect(page.getByLabel('Not (0–100, en fazla 2 ondalık)')).toHaveValue(String(value));
  await expect(page.getByRole('button', { name: 'Notu Güncelle', exact: true })).toBeEnabled();
}

test('Grade lifecycle: create, update, publish, correction, previous snapshot, republish', async ({ page, context }) => {
  await editor(page);
  await page.getByLabel('Not (0–100, en fazla 2 ondalık)').fill('70');
  const created = await mutate(page, 'Taslak Kaydet', 'PUT', 201);
  expect(created.version).toBe(0); expect(created.publishedValue).toBeNull();
  await page.getByLabel('Not (0–100, en fazla 2 ondalık)').fill('75');
  expect((await mutate(page, 'Notu Güncelle', 'PUT')).version).toBe(1);

  // The actual student must not receive the draft, even when it exists in the DB.
  // Reuse this login for the first published observation; preserve the fixture session inventory.
  const observer = await context.newPage();
  await login(observer, 'e2e-student');
  const unpublished = observer.waitForResponse(r =>
    new URL(r.url()).pathname === '/api/v1/me/grades' && r.request().method() === 'GET');
  await observer.getByRole('button', { name: 'Notlarım', exact: true }).click();
  const unpublishedResult = await unpublished;
  expect(unpublishedResult.status()).toBe(200);
  expect(await unpublishedResult.json()).toStrictEqual({ items: [] });
  await expect(observer.getByText('Henüz yayımlanmış bir notunuz bulunmuyor.')).toBeVisible();
  await expect(observer.getByRole('table')).toHaveCount(0);
  await observer.getByRole('button', { name: 'Ana sayfa', exact: true }).click();
  await expect(observer.getByRole('heading', { name: 'Ana sayfa', exact: true })).toBeVisible();

  expect((await mutate(page, 'Notu Yayımla', 'POST')).status).toBe('PUBLISHED');
  await expect(page.getByLabel('Düzeltme gerekçesi')).toBeVisible();
  const published = observer.waitForResponse(r =>
    new URL(r.url()).pathname === '/api/v1/me/grades' && r.request().method() === 'GET');
  await observer.getByRole('button', { name: 'Notlarım', exact: true }).click();
  expect((await published).status()).toBe(200);
  await expectStudentValue(observer, '75');
  await page.getByLabel('Not (0–100, en fazla 2 ondalık)').fill('90');
  await page.getByLabel('Düzeltme gerekçesi').fill('Synthetic reviewed correction');
  const pending = await mutate(page, 'Notu Güncelle', 'PUT');
  expect(pending.status).toBe('CORRECTION_PENDING'); expect(pending.publishedValue).toBe(75);
  await expect(page.getByRole('note')).toContainText('75');
  await studentValue(observer, '75'); await expect(observer.getByRole('cell', { name: '90', exact: true })).toHaveCount(0);
  expect((await mutate(page, 'Notu Yayımla', 'POST')).publishedValue).toBe(90);
  await studentValue(observer, '90'); await observer.close();
});

test('409 stale update locks editor until an explicit real reload', async ({ page }) => {
  const token = await editor(page);
  const headers = { Authorization: `Bearer ${token}` };
  const row = await (await page.request.get(grade, { headers })).json();
  expect((await page.request.put(grade, { headers, data: { value: 91, version: row.version, reason: 'Concurrent synthetic correction' } })).status()).toBe(200);
  await page.getByLabel('Not (0–100, en fazla 2 ondalık)').fill('92');
  await page.getByLabel('Düzeltme gerekçesi').fill('Stale synthetic correction');
  const writes = trackGradeWrites(page);
  expect((await mutate(page, 'Notu Güncelle', 'PUT', 409)).code).toBe('CONFLICT');
  await expect(page.getByRole('alert')).toContainText('409');
  await expect(page.getByRole('button', { name: 'Notu Güncelle', exact: true })).toBeDisabled();
  expect(writes()).toBe(1);
  await reloadGrade(page, 91);
  expect(writes()).toBe(1); // explicit reload is GET, never an automatic PUT replay
});

test('428 real versionless update locks editor and reload recovers without automatic replay', async ({ page }) => {
  const token = await editor(page);
  let injected = false;
  await page.route(`**${grade}`, async route => {
    if (route.request().method() === 'PUT' && !injected) {
      injected = true;
      const payload = route.request().postDataJSON(); delete payload.version;
      await route.continue({ postData: JSON.stringify(payload) }); // real backend returns 428
    } else await route.continue();
  });
  await page.getByLabel('Not (0–100, en fazla 2 ondalık)').fill('93');
  await page.getByLabel('Düzeltme gerekçesi').fill('Versionless synthetic correction');
  const writes = trackGradeWrites(page);
  expect((await mutate(page, 'Notu Güncelle', 'PUT', 428)).code).toBe('PRECONDITION_REQUIRED');
  await expect(page.getByRole('alert')).toContainText('428');
  await expect(page.getByRole('button', { name: 'Notu Güncelle', exact: true })).toBeDisabled();
  expect(writes()).toBe(1);
  await reloadGrade(page, 91);
  expect(writes()).toBe(1); // no automatic mutation after user-requested GET
  const current = await (await page.request.get(grade, { headers: { Authorization: `Bearer ${token}` } })).json();
  expect(current.draftValue).toBe(91); expect(current.publishedValue).toBe(90);
});

test('Cross-user Instructor/Student requests are denied and other student sees no grade', async ({ page }) => {
  const token = await login(page, 'e2e-other-instructor');
  const headers = { Authorization: `Bearer ${token}` };
  expect((await page.request.get('/api/v1/instructor/course-offerings/1/students', { headers })).status()).toBe(403);
  for (const method of ['GET', 'PUT', 'POST']) {
    const response = await page.request.fetch(grade + (method === 'POST' ? '/publication' : ''), {
      method, headers, ...(method === 'GET' ? {} : { data: method === 'POST' ? { version: 0 } : { value: 99, version: 0 } })
    }); expect(response.status()).toBe(403);
  }
  await page.reload(); const studentToken = await login(page, 'e2e-other-student');
  await page.getByRole('button', { name: 'Notlarım', exact: true }).click();
  await expect(page.getByText('Henüz yayımlanmış bir notunuz bulunmuyor.')).toBeVisible();
  expect((await page.request.get(grade, { headers: { Authorization: `Bearer ${studentToken}` } })).status()).toBe(403);
});

test('ADMIN Grade denial covers role navigation, deep links, reads and mutations', async ({ page }) => {
  const token = await login(page, 'e2e-admin'); const headers = { Authorization: `Bearer ${token}` };
  await expect(page.getByRole('button', { name: 'Not yönetimi', exact: true })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Notlarım', exact: true })).toHaveCount(0);
  for (const path of ['/instructor/grades', '/me/grades']) {
    await page.evaluate(value => { window.location.hash = value; }, path);
    await expect(page.getByRole('alert')).toHaveText('Bu sayfaya erişiminiz yok.');
  }
  for (const path of ['/api/v1/me/grades', '/api/v1/instructor/course-offerings', '/api/v1/instructor/course-offerings/1/students', grade])
    expect((await page.request.get(path, { headers })).status()).toBe(403);
  expect((await page.request.put(grade, { headers, data: { value: 99, version: 0, reason: 'Denied' } })).status()).toBe(403);
  expect((await page.request.post(grade + '/publication', { headers, data: { version: 0 } })).status()).toBe(403);
});

test('INACTIVE CourseOffering: four mutations return 403 without writes and published snapshot stays visible', async ({ page, context }) => {
  test.setTimeout(60000);
  const fixture = ownedGradeFixture();
  const previousFiveCounts = JSON.parse(fixture.sql("select json_build_object('accountCount',(select count(*) from account),'sessionCount',(select count(*) from session),'studentCount',(select count(*) from student),'gradeCount',(select count(*) from grade),'auditCount',(select count(*) from grade_audit));"));
  expect(previousFiveCounts).toEqual({ accountCount: 5, sessionCount: 9, studentCount: 2, gradeCount: 1, auditCount: 6 });
  const token = await editor(page); const headers = { Authorization: `Bearer ${token}` };
  const before = await (await page.request.get(grade, { headers })).json();
  expect(before).toMatchObject({ draftValue: 91, publishedValue: 90, status: 'CORRECTION_PENDING', version: 5 });
  const student = await context.newPage(); const studentToken = await login(student, 'e2e-student');
  await student.getByRole('button', { name: 'Notlarım', exact: true }).click(); await expectStudentValue(student, '90');
  const other = await context.newPage(); const otherToken = await login(other, 'e2e-other-student');

  // Only owned synthetic fixture setup. Default IDs advance the already aligned sequences.
  const emptyStudent = Number(fixture.sql("insert into student(student_number,first_name,last_name,email,email_normalized,status) values('E2E-003','Inactive','Empty','inactive-empty@example.test','inactive-empty@example.test','ACTIVE') returning id;"));
  const emptyRegistration = Number(fixture.sql(`insert into enrollment(student_id,course_offering_id) values(${emptyStudent},1) returning id;`));
  const extraStudent = Number(fixture.sql("insert into student(student_number,first_name,last_name,email,email_normalized,status) values('E2E-004','Inactive','Draft','inactive-draft@example.test','inactive-draft@example.test','ACTIVE') returning id;"));
  const draftRegistration = Number(fixture.sql(`insert into enrollment(student_id,course_offering_id) values(${extraStudent},1) returning id;`));
  const draft = `/api/v1/instructor/course-offerings/1/registrations/${draftRegistration}/grade`;
  const created = await page.request.put(draft, { headers, data: { value: 65 } });
  expect(created.status()).toBe(201); expect(await created.json()).toMatchObject({ status: 'DRAFT', version: 0 });
  expect(fixture.sql("update course_offering set status='INACTIVE' where id=1 returning status;")).toBe('INACTIVE');
  const digest = fixture.snapshot();
  const operations: Record<string, unknown>[] = [];
  async function denied(operation: string, response: { status(): number; json(): Promise<{ code: string }> }) {
    expect(response.status()).toBe(403); expect((await response.json()).code).toBe('FORBIDDEN');
    const after = fixture.snapshot(); expect(after).toBe(digest);
    operations.push({ operation, status: 403, code: 'FORBIDDEN', beforeSha256: digest, afterSha256: after });
  }
  const empty = `/api/v1/instructor/course-offerings/1/registrations/${emptyRegistration}/grade`;
  await denied('create', await page.request.put(empty, { headers, data: { value: 60 } }));
  let uiWrites = 0;
  page.on('request', request => { if (new URL(request.url()).pathname.startsWith(grade) && ['PUT', 'POST'].includes(request.method())) uiWrites++; });
  await page.getByLabel('Not (0–100, en fazla 2 ondalık)').fill('92');
  await page.getByLabel('Düzeltme gerekçesi').fill('Synthetic inactive correction');
  const update = page.waitForResponse(r => new URL(r.url()).pathname === grade && r.request().method() === 'PUT');
  await page.getByRole('button', { name: 'Notu Güncelle', exact: true }).click(); await denied('update', await update);
  await expect(page.getByRole('alert')).toContainText('403');
  await expect(page.getByText(/için not kaydedildi/)).toHaveCount(0);
  const republish = page.waitForResponse(r => new URL(r.url()).pathname === grade + '/publication' && r.request().method() === 'POST');
  await page.getByRole('button', { name: 'Notu Yayımla', exact: true }).click(); await denied('republish', await republish);
  await expect(page.getByRole('alert')).toContainText('403'); await expect(page.getByRole('note')).toContainText('90');
  await denied('publish', await page.request.post(draft + '/publication', { headers, data: { version: 0 } }));
  expect(uiWrites).toBe(2); // one deliberate update and one republication; no automatic replay
  expect(await (await page.request.get(grade, { headers })).json()).toEqual(before);
  const visible = await student.request.get('/api/v1/me/grades', { headers: { Authorization: `Bearer ${studentToken}` } });
  expect(visible.status()).toBe(200); expect((await visible.json()).items).toHaveLength(1);
  expect((await visible.json()).items[0].value).toBe(90); await expectStudentValue(student, '90');
  const hidden = await other.request.get('/api/v1/me/grades', { headers: { Authorization: `Bearer ${otherToken}` } });
  expect(hidden.status()).toBe(200); expect(await hidden.json()).toEqual({ items: [] });
  fixture.writeProof({ testId: test.info().title, offeringInactive: true, activeDraftSetupCreated: true,
    ui403Observed: true, studentPublishedSnapshotPreserved: true, otherStudentItemsEmpty: true,
    snapshotSha256: digest, operations, uiWrites, previousFiveCounts });
  await student.close(); await other.close();
});
