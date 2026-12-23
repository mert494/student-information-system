import {test,expect,type Page,type Request,type Response} from '@playwright/test';

const error='Geçersiz kullanıcı adı/e-posta veya şifre.';
const dummy='Wrong-Pass-1';
async function finalUi(page:Page,username:string) {
  await expect(page.getByRole('alert')).toHaveCount(1);await expect(page.getByRole('alert')).toHaveText(error);
  await expect(page.getByText('Giriş başarısız.',{exact:true})).toHaveCount(0);
  for(const label of ['E-posta veya Kullanıcı Adı','Şifre']) {
    const field=page.getByLabel(label,{exact:true});await expect(field).toHaveAttribute('aria-invalid','true');
    await expect(field).toHaveAccessibleDescription(error);await expect(field).toBeEditable();
  }
  await expect(page.getByRole('button',{name:'Giriş Yap',exact:true})).toHaveAttribute('aria-disabled','false');
  await expect(page.locator('form')).toHaveAttribute('aria-busy','false');
  await expect(page.getByRole('status')).toHaveCount(1);await expect(page.getByRole('status')).toBeEmpty();
  await expect(page.getByLabel('E-posta veya Kullanıcı Adı',{exact:true})).toHaveValue(username);
  await expect(page.getByLabel('Şifre',{exact:true})).toHaveValue(dummy);
  await expect(page).toHaveURL(new URL('/',process.env.SIS_PRODUCT_E2E_BASE_URL).toString());
  await expect(page.getByRole('heading',{name:'Oturum bilgisi',exact:true})).toHaveCount(0);
}
async function api(response:Response,requests:Request[]) {
  expect(response.status()).toBe(401);expect(response.headers()['content-type']).toBe('application/json');
  expect(response.headers()['cache-control']).toBe('no-store');const body=await response.json();
  expect(Object.keys(body).sort()).toEqual(['code','details','message','requestId']);
  expect(body.code).toBe('UNAUTHENTICATED');expect(body.message).toBe('Authentication is required');expect(body.details).toEqual([]);
  expect(body.requestId).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i);
  expect(body.accessToken).toBeUndefined();expect(requests).toHaveLength(1);
  expect(requests[0].method()).toBe('POST');expect(new URL(requests[0].url()).pathname).toBe('/api/v1/auth/login');
  expect(Object.keys(requests[0].postDataJSON()).sort()).toEqual(['password','username']);
}
for(const pending of [false,true]) {
  test(pending?'E2E-02-d':'E2E-02-b',async({page},info)=>{
    expect(info.project.retries).toBe(0);expect(info.retry).toBe(0);
    const username='e2e-unknown-'+String(info.config.metadata.runId);const requests:Request[]=[];
    page.on('request',request=>{if(new URL(request.url()).pathname.startsWith('/api/v1'))requests.push(request);});
    let release!:()=>void,held!:()=>void;
    const heldPromise=new Promise<void>(resolve=>{held=resolve;});const gate=new Promise<void>(resolve=>{release=resolve;});
    if(pending)await page.route('**/api/v1/auth/login',async route=>{held();await gate;await route.continue();});
    await page.goto('/');await page.getByLabel('E-posta veya Kullanıcı Adı',{exact:true}).fill(username);
    const password=page.getByLabel('Şifre',{exact:true});await password.fill(dummy);
    const responsePromise=page.waitForResponse(r=>new URL(r.url()).pathname==='/api/v1/auth/login');
    try {
      await password.press('Enter');
      if(pending) {
        await heldPromise;await password.press('Enter');
        const button=page.getByRole('button',{name:'Giriş yapılıyor...',exact:true});
        await expect(button).toHaveAttribute('aria-disabled','true');
        const box=await button.boundingBox();expect(box).not.toBeNull();await page.mouse.click(box!.x+box!.width/2,box!.y+box!.height/2);
        await password.press('x');await expect(password).toHaveValue(dummy);
        await expect(page.locator('form')).toHaveAttribute('aria-busy','true');
        await expect(page.getByRole('status').filter({hasText:'Giriş isteği işleniyor.'})).toHaveText('Giriş isteği işleniyor.');
        for(const field of [password,page.getByLabel('E-posta veya Kullanıcı Adı',{exact:true})]) {
          await expect(field).toHaveJSProperty('readOnly',true);await expect(field).toHaveAttribute('aria-disabled','true');
        }
        await expect(page.getByRole('alert')).toHaveCount(0);
        await expect(page.getByLabel('E-posta veya Kullanıcı Adı',{exact:true})).toHaveValue(username);
        expect(requests).toHaveLength(1);release();
      }
      const response=await responsePromise;await finalUi(page,username);await api(response,requests);
    } finally {release();}
  });
}
