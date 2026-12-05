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

test('one IPO accepts everyone together and records zero allotment in one save after a shared review', async ({ page }) => {
  test.setTimeout(90000);
  const issue = await newIssue(page);
  const before = await (await page.request.get('/api/v1/snapshot')).json();
  await page.getByRole('button', { name: 'Add applicants', exact: true }).click();
  let dialog = page.getByRole('dialog');
  await dialog.getByRole('button', { name: 'Select everyone', exact: true }).click();
  await dialog.getByLabel('Participant profit share (%)', { exact: true }).fill('40');
  await dialog.getByLabel('Profit agreement reference', { exact: true }).fill('FICTIONAL-GROUP-PROFIT');
  await dialog.getByLabel('Separate loss agreement reference', { exact: true }).fill('FICTIONAL-GROUP-LOSS');
  await dialog.getByRole('checkbox', { name: /^Each selected person/ }).check();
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
  await dialog.getByRole('button', { name: 'Record shared review' }).click();
  await dialog.getByLabel('Professional name and review reference').fill('Fictional professional review - UI fixture');
  await dialog.getByRole('checkbox', { name: /^The professional approved/ }).check();
  await dialog.getByRole('button', { name: 'Save review', exact: true }).click();
  await expect(dialog).toHaveCount(0);
  await workspace.getByRole('button', { name: 'Nobody allotted', exact: true }).click();
  dialog = page.getByRole('dialog');
  await dialog.getByRole('checkbox', { name: /^I checked the results/ }).check();
  await dialog.getByRole('button', { name: 'Save for everyone', exact: true }).click();
  await expect(dialog).toHaveCount(0);
  await expect(workspace.getByRole('button', { name: 'Nobody allotted', exact: true })).toBeDisabled();
  const after = await (await page.request.get('/api/v1/snapshot')).json();
  const apps = after.applications.filter((a: { ipo_id: string }) => a.ipo_id === issue.id);
  expect(apps.every((a: { status: string; reference: string; block_confirmed: boolean }) => a.status === 'Not Allotted' && a.reference.startsWith('APP-') && !a.block_confirmed)).toBe(true);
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
  await dialog.getByRole('checkbox', { name: /^Each selected person/ }).check();
  const save = dialog.getByRole('button', { name: /^Add \d+ applicants$/, exact: true });
  await expect(save).toBeVisible();
  const bounds = await save.boundingBox();
  expect(bounds!.x).toBeGreaterThanOrEqual(0);
  expect(bounds!.x + bounds!.width).toBeLessThanOrEqual(320);
  expect(await dialog.evaluate(el => el.scrollWidth <= el.clientWidth)).toBe(true);
  await dialog.locator('fieldset').getByRole('button', { name: /Different ownership/ }).scrollIntoViewIfNeeded();
  await page.screenshot({ path: 'artifacts/ipo-group-setup-phone.png', animations: 'disabled' });
  await dialog.getByRole('button', { name: /Different ownership/ }).click();
  await expect(page.getByRole('heading', { name: 'Register application', exact: true })).toBeVisible();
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
