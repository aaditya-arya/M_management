import { test, expect } from '@playwright/test';
import type { Cookie } from '@playwright/test';

let cookies: Cookie[];
test.beforeAll(async ({ request }) => {
  expect((await request.post('/api/v1/auth/login', { data: { email: 'admin@ipoledger.demo', password: 'LedgerDemo!2026' } })).ok()).toBe(true);
  cookies = (await request.storageState()).cookies;
});
test.beforeEach(async ({ context, page }) => {
  await context.addCookies(cookies);
  await page.goto('/#applications');
  await expect(page.locator('main h1')).toHaveText('Applications');
});

async function newIssue(page: import('@playwright/test').Page) {
  const response = await page.request.post('/api/v1/ipos', { headers: { 'X-Requested-With': 'IPO-Ledger' }, data: { company: `Group UI ${Date.now()}`, category: 'Mainboard', open_date: '2026-01-01', close_date: '2026-01-04', allotment_date: '2026-01-06', listing_date: '2026-01-09', price: '100', price_low: '90', lot_size: 10, status: 'Listed' } });
  expect(response.ok()).toBe(true);
  const issue = await response.json();
  await page.reload();
  await page.getByLabel('Choose IPO').selectOption(issue.id);
  return issue;
}

test('adding applicants and recording zero allotment needs no profit split or review', async ({ page }) => {
  test.setTimeout(90000);
  const issue = await newIssue(page);
  const before = await (await page.request.get('/api/v1/snapshot')).json();
  await page.getByRole('button', { name: 'Add applicants', exact: true }).click();
  let dialog = page.getByRole('dialog');
  await dialog.getByRole('button', { name: 'Select everyone', exact: true }).click();
  await expect(dialog.getByText('Shared profit & loss arrangement', { exact: true })).toHaveCount(0);
  await expect(dialog.getByRole('checkbox', { name: /^Each selected person/ })).toHaveCount(0);
  await expect(dialog.getByLabel('Profit agreement reference', { exact: true })).toHaveCount(0);
  await expect(dialog.getByText('Unique application reference', { exact: true })).toHaveCount(0);
  await expect(dialog.getByText('Notes', { exact: true })).toHaveCount(0);
  await expect(dialog.getByText('₹1,000.00 per person', { exact: false })).toBeVisible();
  await dialog.getByRole('button', { name: /^Add \d+ applicants$/, exact: true }).click();
  await expect(dialog).toHaveCount(0);
  const workspace = page.getByRole('region', { name: 'IPO applicants and results' });
  await expect(workspace.locator('.ipo-applicant')).toHaveCount(before.people.filter((p: { status: string }) => p.status === 'Active').length);
  await workspace.getByRole('button', { name: 'Nobody allotted', exact: true }).click();
  dialog = page.getByRole('dialog');
  await expect(dialog.getByRole('button', { name: 'Save for everyone' })).toBeDisabled();
  await expect(dialog.getByRole('button', { name: /review/i })).toHaveCount(0);
  await dialog.getByRole('checkbox', { name: /^Everyone listed received zero shares/ }).check();
  await dialog.getByRole('button', { name: 'Save for everyone', exact: true }).click();
  await expect(dialog).toHaveCount(0);
  await expect(workspace.getByRole('button', { name: 'Nobody allotted', exact: true })).toBeDisabled();
  const after = await (await page.request.get('/api/v1/snapshot')).json();
  const apps = after.applications.filter((a: { ipo_id: string }) => a.ipo_id === issue.id);
  expect(apps.every((a: { status: string; reference: string; block_confirmed: boolean }) => a.status === 'Not Allotted' && a.reference.startsWith('APP-') && !a.block_confirmed)).toBe(true);
  expect(after.agreements.filter((g: { application_id: string }) => apps.some((a: { id: string }) => a.id === g.application_id))).toEqual([]);
  expect(apps.every((a: { compliance_status: string }) => a.compliance_status === 'Pending')).toBe(true);
  expect(after.journals).toEqual(before.journals);
  expect(after.kpis.cash).toEqual(before.kpis.cash);
  expect(after.kpis.advances).toEqual(before.kpis.advances);
  await page.screenshot({ path: 'artifacts/ipo-everyone-not-allotted.png', animations: 'disabled' });
});

test('group setup fits a small phone and leaves ownership exceptions available', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 568 });
  await newIssue(page);
  await page.getByRole('button', { name: 'Add applicants', exact: true }).click();
  const dialog = page.getByRole('dialog');
  await dialog.getByRole('button', { name: 'Select everyone', exact: true }).click();
  const save = dialog.getByRole('button', { name: /^Add \d+ applicants$/, exact: true });
  await expect(save).toBeVisible();
  const bounds = await save.boundingBox();
  expect(bounds!.x).toBeGreaterThanOrEqual(0);
  expect(bounds!.x + bounds!.width).toBeLessThanOrEqual(320);
  expect(await dialog.evaluate(el => el.scrollWidth <= el.clientWidth)).toBe(true);
  await expect(dialog.getByText('Shared profit & loss arrangement')).toHaveCount(0);
  await page.screenshot({ path: 'artifacts/ipo-group-setup-phone.png', animations: 'disabled' });
  await dialog.getByText('Different account details', { exact: true }).click();
  await dialog.getByRole('button', { name: 'Add one applicant with separate account details', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Add an applicant', exact: true })).toBeVisible();
  await page.getByRole('dialog').getByText('More details (optional)', { exact: true }).click();
  await expect(page.getByRole('combobox', { name: 'Securities holder', exact: true })).toBeVisible();
  await expect(page.getByRole('combobox', { name: 'IPO', exact: true })).toHaveValue((await page.getByLabel('Choose IPO').inputValue()));
});

test('optional notes are tucked away and sale date uses plain language with today as default', async ({ page }) => {
  await page.getByRole('button', { name: 'Add record', exact: true }).click();
  await page.getByRole('button', { name: 'Participant', exact: true }).click();
  const dialog = page.getByRole('dialog');
  await expect(dialog.getByLabel('Internal notes', { exact: false })).toBeHidden();
  await dialog.getByText('More details (optional)', { exact: true }).click();
  await expect(dialog.getByLabel('Internal notes', { exact: false })).toBeVisible();
  await dialog.getByRole('button', { name: 'Close dialog' }).click();
  await page.getByRole('button', { name: 'Add record', exact: true }).click();
  await page.getByRole('button', { name: 'Share sale', exact: true }).click();
  await expect(dialog.getByText(/^Sold on .*change date$/)).toBeVisible();
  await expect(dialog.getByLabel('Sold on', { exact: true })).toBeHidden();
  await dialog.getByText(/^Sold on .*change date$/).click();
  await expect(dialog.getByLabel('Sold on', { exact: true })).toBeVisible();
  await expect(dialog.getByText('Transaction date', { exact: true })).toHaveCount(0);
});

test('profit sharing is requested only for the first sale and saved with that sale', async ({ page }) => {
  const issue = await newIssue(page);
  const headers = { 'X-Requested-With': 'IPO-Ledger' };
  const before = await (await page.request.get('/api/v1/snapshot')).json();
  const person = before.people.find((p: { outstanding: string }) => Number(p.outstanding) >= 1000);
  async function post(path: string, data: unknown) {
    const response = await page.request.post('/api/v1' + path, { headers, data });
    expect(response.ok(), await response.text()).toBe(true);
    return response.json();
  }
  const app = await post('/applications', { ipo_id: issue.id, participant_id: person.id, holder_id: person.id, beneficial_owner_id: person.id, applied_date: '2026-01-03', lots: 1, bid: '100' });
  await post(`/applications/${app.id}/review`, { status: 'Approved', reference: 'Fictional funding and ownership review', date: '2026-01-03' });
  await post(`/applications/${app.id}/status`, { status: 'Submitted', reference: 'FICTIONAL-SUBMISSION' });
  await post(`/applications/${app.id}/status`, { status: 'Block Confirmed', block_amount: '1000', reference: 'FICTIONAL-BANK-BLOCK' });
  await post(`/applications/${app.id}/allotment`, { date: '2026-01-10', reference: 'FICTIONAL-DEBIT', idempotency_key: crypto.randomUUID(), quantity: 10, actual_debit: '1000', purchase_charges: '0', confirmed: true });
  const funded = await (await page.request.get('/api/v1/snapshot')).json();
  expect(funded.agreements.some((g: { application_id: string }) => g.application_id === app.id)).toBe(false);
  await page.reload();
  await page.getByRole('button', { name: 'Add record', exact: true }).click();
  await page.getByRole('button', { name: 'Share sale', exact: true }).click();
  const dialog = page.getByRole('dialog');
  await dialog.getByRole('combobox', { name: 'Allotted application', exact: true }).selectOption(app.id);
  await expect(dialog.getByRole('heading', { name: 'Split the sale result' })).toBeVisible();
  await expect(dialog.getByLabel('Profit agreement reference', { exact: true })).toBeHidden();
  await dialog.getByLabel('Quantity sold', { exact: true }).fill('5');
  await dialog.getByLabel('Sale price per share (₹)', { exact: true }).fill('150');
  await dialog.getByLabel('Fees & taxes (₹)', { exact: true }).fill('1.01');
  await dialog.getByLabel('Bank / document reference').fill(`FICTIONAL-FIRST-SALE-${app.id}`);
  await dialog.getByLabel('Participant gets (%)', { exact: true }).fill('25');
  await dialog.getByLabel('Participant covers losses (%)', { exact: true }).fill('50');
  await dialog.getByRole('checkbox', { name: 'These are our agreed profit and loss shares.', exact: true }).check();
  const legacyHolding=funded.investments.find((i:{application_id:string;remaining_qty:number})=>i.application_id!==app.id&&i.remaining_qty>0&&funded.agreements.some((g:{application_id:string})=>g.application_id===i.application_id));
  await dialog.getByRole('combobox', { name: 'Allotted application', exact: true }).selectOption(legacyHolding.application_id);
  await expect(dialog.getByRole('heading', { name: 'Split the sale result' })).toHaveCount(0);
  await dialog.getByRole('combobox', { name: 'Allotted application', exact: true }).selectOption(app.id);
  await expect(dialog.getByLabel('Participant gets (%)', { exact: true })).toHaveValue('');
  await expect(dialog.getByRole('checkbox', { name: 'These are our agreed profit and loss shares.', exact: true })).not.toBeChecked();
  await dialog.getByLabel('Participant gets (%)', { exact: true }).fill('25');
  await dialog.getByRole('checkbox', { name: 'These are our agreed profit and loss shares.', exact: true }).check();
  await dialog.getByLabel('Participant covers losses (%)', { exact: true }).fill('50');
  await expect(dialog.getByRole('checkbox', { name: 'These are our agreed profit and loss shares.', exact: true })).not.toBeChecked();
  await dialog.getByRole('checkbox', { name: 'These are our agreed profit and loss shares.', exact: true }).check();
  await page.screenshot({ path: 'artifacts/deferred-sale-split.png', animations: 'disabled' });
  await dialog.getByRole('button', { name: 'Save record', exact: true }).click();
  await expect(dialog).toHaveCount(0);
  const after = await (await page.request.get('/api/v1/snapshot')).json();
  const agreement = after.agreements.find((g: { application_id: string }) => g.application_id === app.id);
  expect(agreement.participant_bps).toBe(2500);
  expect(agreement.loss_participant_bps).toBe(5000);
  expect(after.trades.find((t: { application_id: string }) => t.application_id === app.id).pnl).toBe('248.99');
});

test('per-person bank blocks, non-allotment unblocks, and batch transfers stay simple and accurate', async ({ page }) => {
  test.setTimeout(90000);
  const issue = await newIssue(page);
  const before = await (await page.request.get('/api/v1/snapshot')).json();
  const activeCount = before.people.filter((p: { status: string }) => p.status === 'Active').length;
  const workspace = page.getByRole('region', { name: 'IPO applicants and results' });

  // 1. Add applicants without marking blocked, mark Nobody allotted, then mark blocked and unblocked in 1 click each.
  await page.getByRole('button', { name: 'Add applicants', exact: true }).click();
  let dialog = page.getByRole('dialog');
  await dialog.getByRole('button', { name: 'Select everyone', exact: true }).click();
  await dialog.getByRole('button', { name: /^Add \d+ applicants$/, exact: true }).click();
  await expect(dialog).toHaveCount(0);

  await expect(workspace.locator('.ipo-money-strip')).toContainText(`₹${(activeCount * 1000).toLocaleString('en-IN')}`);
  await workspace.getByRole('button', { name: 'Nobody allotted', exact: true }).click();
  dialog = page.getByRole('dialog');
  await dialog.getByRole('checkbox', { name: /^Everyone listed received zero shares/ }).check();
  await dialog.getByRole('button', { name: 'Save for everyone', exact: true }).click();
  await expect(dialog).toHaveCount(0);

  // Mark ₹1,000 blocked for everyone on Not Allotted rows.
  await workspace.getByRole('button', { name: /Mark .* blocked/ }).click();
  dialog = page.getByRole('dialog');
  await dialog.getByRole('checkbox', { name: /^Bank \/ UPI mandates are blocked/ }).check();
  await dialog.getByRole('button', { name: 'Save for everyone', exact: true }).click();
  await expect(dialog).toHaveCount(0);

  const afterBlock = await (await page.request.get('/api/v1/snapshot')).json();
  expect(Number(afterBlock.kpis.blocked) - Number(before.kpis.blocked)).toBe(activeCount * 1000);
  expect(afterBlock.kpis.cash).toBe(before.kpis.cash);

  // Verify Overview Reported blocked reflects the change.
  await page.locator('.sidebar').getByRole('button', { name: 'Overview', exact: true }).click();
  await expect(page.locator('.blocked-callout')).toContainText(new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 }).format(Number(afterBlock.kpis.blocked)));

  // Return to Applications and confirm Money unblocked.
  await page.locator('.blocked-callout').click();
  await expect(page.locator('main h1')).toHaveText('Applications');
  await page.getByLabel('Choose IPO').selectOption(issue.id);
  await workspace.getByRole('button', { name: /Money unblocked/ }).click();
  dialog = page.getByRole('dialog');
  await dialog.getByRole('checkbox', { name: /^Their bank blocks were released/ }).check();
  await dialog.getByRole('button', { name: 'Save for everyone', exact: true }).click();
  await expect(dialog).toHaveCount(0);

  const afterUnblock = await (await page.request.get('/api/v1/snapshot')).json();
  expect(afterUnblock.kpis.blocked).toBe(before.kpis.blocked);
  expect(afterUnblock.kpis.cash).toBe(before.kpis.cash);

  // 2. Test batch transfer and reverse the test journals cleanly afterward.
  await workspace.getByRole('button', { name: 'Send / return money', exact: true }).click();
  dialog = page.getByRole('dialog');
  const ref = `BATCH-E2E-${Date.now()}`;
  await dialog.getByLabel('Bank / UPI reference', { exact: true }).fill(ref);
  await dialog.getByRole('checkbox', { name: /^I have verified the actual bank/ }).check();
  await dialog.getByRole('button', { name: /^Send / }).click();
  await expect(dialog).toHaveCount(0);

  const afterBatch = await (await page.request.get('/api/v1/snapshot')).json();
  expect(Math.round((Number(before.kpis.cash) - Number(afterBatch.kpis.cash)) * 100)).toBe(activeCount * 100000);
  expect(afterBatch.reconciliation.balanced).toBe(true);

  const createdJournals = afterBatch.journals.filter((j: { reference: string }) => j.reference === ref);
  expect(createdJournals).toHaveLength(activeCount);
  for (const j of createdJournals) {
    const rev = await page.request.post(`/api/v1/journals/${j.id}/reverse`, {
      headers: { 'X-Requested-With': 'IPO-Ledger' },
      data: { date: new Date().toISOString().slice(0, 10), reference: `REV-${ref}-${j.id.slice(0, 6)}`, idempotency_key: crypto.randomUUID(), reason: 'Reverse automated Playwright batch transfer test' },
    });
    expect(rev.ok()).toBe(true);
  }

  // 3. Adding applicants with the mandate-blocked checkbox sets blocked amounts right away and fits 320px phone width.
  const issue2 = await newIssue(page);
  await page.setViewportSize({ width: 320, height: 568 });
  await page.getByRole('button', { name: 'Add applicants', exact: true }).click();
  dialog = page.getByRole('dialog');
  await dialog.getByRole('button', { name: 'Select everyone', exact: true }).click();
  await dialog.getByRole('checkbox', { name: /^UPI \/ ASBA mandate already blocked/ }).check();
  await dialog.getByRole('button', { name: /^Add \d+ applicants$/, exact: true }).click();
  await expect(dialog).toHaveCount(0);
  const snap2 = await (await page.request.get('/api/v1/snapshot')).json();
  const apps2 = snap2.applications.filter((a: { ipo_id: string }) => a.ipo_id === issue2.id);
  expect(apps2.every((a: { block_confirmed: boolean; blocked: string }) => a.block_confirmed && a.blocked === '1000.00')).toBe(true);
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
});
