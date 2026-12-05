import { test,expect } from '@playwright/test';
import type { Cookie } from '@playwright/test';

let cookies: Cookie[] = [];
test.beforeAll(async ({ request }) => {
  const login = await request.post('/api/v1/auth/login', { data: { email: 'admin@ipoledger.demo', password: 'LedgerDemo!2026' } });
  expect(login.ok()).toBe(true);
  cookies = (await request.storageState()).cookies;
});

test.beforeEach(async({page,context})=>{
  await context.addCookies(cookies);
  await page.goto('/');
  await expect(page.getByRole('heading',{name:'Overview'})).toBeVisible({timeout:15000});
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
  await expect(dialog.getByRole('checkbox')).toHaveCount(0);
  await expect(dialog.locator('.save-confirmation')).toContainText('the actual payment or receipt');
  await dialog.getByRole('button',{name:'Confirm and save'}).click();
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
  await expect(page.getByRole('heading',{name:'Overview'})).toBeVisible();
  const overflow=await page.evaluate(()=>document.documentElement.scrollWidth>window.innerWidth);
  expect(overflow).toBe(false);
  await page.screenshot({path:'artifacts/dashboard-mobile.png',fullPage:true});
  await page.locator('.sidebar').getByRole('button',{name:'Applications',exact:true}).click();
  await page.getByText(/^Individual application records/).click();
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

test('interactive ledger filters cash direction, people and underlying accounts', async ({ page }) => {
  const data = await (await page.request.get('/api/v1/snapshot')).json();
  await page.locator('.sidebar').getByRole('button', { name: 'Transactions', exact: true }).click();
  const ledger = page.getByRole('region', { name: 'Interactive ledger' });
  await ledger.getByRole('button', { name: 'Filters', exact: true }).click();
  await ledger.getByLabel('Ledger person', { exact: true }).selectOption(data.people[0].id);
  await ledger.getByRole('button', { name: 'No cash movement', exact: true }).click();
  const rows = ledger.locator('.ledger-record');
  await expect(rows.first()).toBeVisible();
  for (const row of await rows.all()) {
    await expect(row).toContainText(data.people[0].name);
    await expect(row).toContainText('No cash movement');
  }
  await rows.first().getByRole('button').first().click();
  await expect(rows.first().locator('.entry-grid')).toContainText('Debit');
  await expect(rows.first().locator('.entry-grid')).toContainText('Credit');
  await ledger.getByRole('button', { name: 'Debit and credit view', exact: true }).click();
  await expect(ledger.locator('.entry-view')).toBeVisible();
  await ledger.getByRole('button', { name: 'Clear filters', exact: true }).click();
  await ledger.getByRole('button', { name: 'Journal view', exact: true }).click();
  await ledger.getByRole('button', { name: 'Cash out', exact: true }).click();
  await expect(ledger.locator('.ledger-record').first()).toContainText('cash');
});

test('overview widgets persist and workspace search opens source details', async ({ page }) => {
  await expect(page.getByRole('heading', { name: 'Capital allocation', exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Customize view', exact: true }).click();
  await page.getByRole('checkbox', { name: 'Capital allocation', exact: true }).uncheck();
  await expect(page.getByRole('heading', { name: 'Capital allocation', exact: true })).not.toBeVisible();
  await page.reload();
  await expect(page.getByRole('heading', { name: 'Overview' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Capital allocation', exact: true })).not.toBeVisible();
  await page.getByRole('button', { name: 'Customize view', exact: true }).click();
  await page.getByRole('checkbox', { name: 'Capital allocation', exact: true }).check();
  await page.getByRole('button', { name: 'Close customization' }).click();
  await expect(page.getByRole('heading', { name: 'Capital allocation', exact: true })).toBeVisible();
  await page.getByRole('textbox', { name: 'Search workspace' }).fill('Priya Sharma');
  await page.locator('.workspace-search-results').getByRole('button').first().click();
  await expect(page.getByRole('dialog')).toContainText('Priya Sharma');
});

test('capital metrics drill into the matching ledger account', async ({ page }) => {
  await page.locator('.position-metric').filter({ hasText: 'Available cash' }).click();
  await expect(page.locator('main h1')).toHaveText('Transactions');
  await expect(page.getByLabel('Ledger account', { exact: true })).toHaveValue('bank');
  await page.getByRole('button', { name: 'No cash movement', exact: true }).click();
  await expect(page.getByText('No movements match this view')).toBeVisible();
});

test('empty dashboard and zero-count pipeline preserve the chosen status', async ({ page }) => {
  const original = await (await page.request.get('/api/v1/snapshot')).json();
  const empty = { ...original, kpis: Object.fromEntries(Object.entries(original.kpis).map(([key, value]) => [key, typeof value === 'number' ? 0 : '0.00'])),
    people: [], ipos: [], applications: [], agreements: [], investments: [], trades: [], allocations: [], settlements: [], journals: [], activity: [], notifications: [], monthly: [],
    reconciliation: { balanced: true, holdings_match: true, journal_count: 0, issues: [] } };
  await page.route('**/api/v1/snapshot', route => route.fulfill({ json: empty }));
  await page.reload();
  await expect(page.getByRole('heading', { name: 'Overview' })).toBeVisible();
  await expect(page.getByText('No transactions in this period')).toBeVisible();
  await page.locator('.pipeline-statuses').getByRole('button', { name: /Shares allotted/ }).click();
  await expect(page.getByLabel('Filter status', { exact: true })).toHaveValue('Allotted');
  await expect(page.getByText('No applications found')).toBeVisible();
});
