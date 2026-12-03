import { test,expect } from '@playwright/test';

test.beforeEach(async({page})=>{
  await page.goto('/');
  await page.getByRole('button',{name:'Open demo workspace'}).click();
  await expect(page.getByRole('heading',{name:'Your capital, in perspective.'})).toBeVisible();
});

test('dashboard reconciles with API and navigation works',async({page})=>{
  const errors:string[]=[];page.on('pageerror',e=>errors.push(e.message));
  const snapshot=await page.request.get('/api/v1/snapshot');const d=await snapshot.json();
  expect(d.reconciliation.balanced).toBe(true);expect(d.reconciliation.holdings_match).toBe(true);
  await expect(page.locator('.kpi').first()).toContainText(new Intl.NumberFormat('en-IN',{style:'currency',currency:'INR',maximumFractionDigits:0}).format(Number(d.kpis.capital)));
  await page.screenshot({path:'artifacts/dashboard-desktop.png',fullPage:true});
  for(const name of ['People','IPOs','Applications','Capital Management','Investments & Shares','Profit & Loss','Settlements','Transactions','Reports','Settings & preferences']){
    await page.locator('.sidebar').getByRole('button',{name,exact:true}).click();
    await expect(page.locator('main h1')).toHaveText(name==='Settings & preferences'?'Settings':name);
    await expect(page.locator('main')).not.toContainText('Request failed');
  }
  expect(errors).toEqual([]);
});

test('participant details, statement export, search and dark theme',async({page})=>{
  await page.locator('.sidebar').getByRole('button',{name:'People',exact:true}).click();
  await page.getByRole('textbox',{name:'Search records'}).fill('Priya');
  await expect(page.locator('.person-card')).toHaveCount(1);
  await page.getByRole('button',{name:'Open profile & statement'}).click();
  await expect(page.getByRole('dialog')).toContainText('Priya Sharma');
  await page.getByRole('button',{name:'Applications',exact:true}).last().click();
  await expect(page.getByRole('dialog').locator('.record-list button').first()).toBeVisible();
  await page.getByRole('button',{name:'Close dialog'}).click();
  await page.getByRole('button',{name:'Toggle color theme'}).click();
  await expect(page.locator('html')).toHaveAttribute('data-theme','dark');
  await page.screenshot({path:'artifacts/people-dark.png',fullPage:true});
  await page.locator('.sidebar').getByRole('button',{name:'Reports',exact:true}).click();
  const [download]=await Promise.all([page.waitForEvent('download'),page.getByRole('link',{name:'Download XLSX'}).click()]);
  expect(download.suggestedFilename()).toContain('.xlsx');
});

test('actual form records a capital contribution once and updates ledger',async({page})=>{
  const d=await(await page.request.get('/api/v1/snapshot')).json();
  await page.getByRole('button',{name:'Add record'}).click();
  await page.getByRole('button',{name:'Capital movement',exact:true}).click();
  const dialog=page.getByRole('dialog');
  await dialog.getByLabel('Transaction type').selectOption('Additional Capital');
  await dialog.getByLabel('Amount (₹)',{exact:true}).fill('123.45');
  await dialog.getByLabel('Bank / document reference').fill('E2E-'+Date.now());
  await dialog.getByLabel('I have verified the actual payment or receipt').check();
  await dialog.getByRole('button',{name:'Save record'}).click();
  await expect(dialog).not.toBeVisible();
  const after=await(await page.request.get('/api/v1/snapshot')).json();
  expect(Math.round(Number(after.kpis.capital)*100)-Math.round(Number(d.kpis.capital)*100)).toBe(12345);
  expect(after.reconciliation.balanced).toBe(true);
  // Restore the demo balance through the supported append-only correction workflow.
  const j=after.journals.find((j:any)=>j.reference.startsWith('E2E-'));
  const result=await page.request.post(`/api/v1/journals/${j.id}/reverse`,{headers:{'X-Requested-With':'IPO-Ledger'},data:{date:new Date().toISOString().slice(0,10),reference:'E2E-CORRECTION-'+Date.now(),idempotency_key:crypto.randomUUID(),reason:'Reverse automated browser test contribution'}});
  expect(result.ok()).toBe(true);
});

test('responsive dashboard stays usable on phone',async({page})=>{
  await page.setViewportSize({width:390,height:844});
  await expect(page.getByRole('heading',{name:'Your capital, in perspective.'})).toBeVisible();
  const overflow=await page.evaluate(()=>document.documentElement.scrollWidth>window.innerWidth);
  expect(overflow).toBe(false);
  await page.screenshot({path:'artifacts/dashboard-mobile.png',fullPage:true});
  await page.locator('.sidebar').getByRole('button',{name:'Applications',exact:true}).click();
  await page.locator('tbody tr').first().click();
  await expect(page.getByRole('dialog')).toContainText('Applicant');
});

test('a separate API client invalidates the open dashboard immediately',async({page})=>{
  const before=await(await page.request.get('/api/v1/snapshot')).json();
  const result=await page.request.post('/api/v1/capital',{headers:{'X-Requested-With':'IPO-Ledger'},data:{date:new Date().toISOString().slice(0,10),reference:'SYNC-E2E-'+Date.now(),idempotency_key:crypto.randomUUID(),kind:'Additional Capital',amount:'101'}});
  expect(result.ok()).toBe(true);
  const journal=await result.json();
  const expected=new Intl.NumberFormat('en-IN',{style:'currency',currency:'INR',maximumFractionDigits:0}).format(Number(before.kpis.capital)+101);
  await expect(page.locator('.kpi').first()).toContainText(expected,{timeout:8000});
  const reverse=await page.request.post(`/api/v1/journals/${journal.id}/reverse`,{headers:{'X-Requested-With':'IPO-Ledger'},data:{date:new Date().toISOString().slice(0,10),reference:'SYNC-CORRECTION-'+Date.now(),idempotency_key:crypto.randomUUID(),reason:'Reverse independent synchronization test contribution'}});
  expect(reverse.ok()).toBe(true);
});
