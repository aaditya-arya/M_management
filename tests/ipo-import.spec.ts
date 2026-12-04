import { test, expect } from '@playwright/test';

const url = 'https://www.ipoji.com/ipo/matangi-rubber-ipo';
const preview = {
  fields: { company: 'Matangi Rubber', category: 'Mainboard', open_date: '2026-12-01', close_date: '2026-12-03', allotment_date: '2026-12-04', listing_date: '2026-12-08', price_low: '163.00', price: '172.00', lot_size: 87, registrar: 'Bigshare Services Pvt.Ltd.', status: 'Allotment Pending' },
  source_url: url, fetched_at: '2026-12-04T20:45:00+05:30', missing_fields: [] as string[], warnings: ['Review the imported details before saving.'],
};

test.beforeEach(async ({ page }) => {
  await page.goto('/');
  await page.getByRole('button', { name: 'Open demo workspace' }).click();
  await page.getByRole('button', { name: 'Add record', exact: true }).click();
  await page.getByRole('button', { name: 'IPO issue', exact: true }).click();
  await expect(page.getByRole('dialog')).toBeVisible();
});

test('link fills editable details without saving; save works without a symbol', async ({ page }) => {
  const dialog = page.getByRole('dialog');
  await expect(dialog.getByLabel('Opening date', { exact: true })).toHaveValue('');
  await expect(dialog.getByLabel(/symbol/i)).toHaveCount(0);
  const before = await (await page.request.get('/api/v1/snapshot')).json();
  let finish!: () => void;
  const pending = new Promise<void>(resolve => { finish = resolve; });
  await page.route('**/api/v1/ipos/import-preview', async route => { await pending; await route.fulfill({ json: preview }); });
  await dialog.getByLabel('IPOji page link').fill(url);
  await dialog.getByLabel('IPOji page link').press('Enter');
  await expect(dialog.getByRole('button', { name: 'Save record' })).toBeDisabled();
  await expect(dialog.getByRole('button', { name: 'Close dialog' })).toBeDisabled();
  finish();
  await expect(dialog.getByRole('status')).toContainText('Details filled');
  await expect(dialog.getByLabel('Company name')).toHaveValue('Matangi Rubber');
  await expect(dialog.getByLabel('Opening date', { exact: true })).toHaveValue('01/12/2026');
  await expect(dialog.getByLabel('Listing date', { exact: true })).toHaveValue('08/12/2026');
  await expect(dialog.getByLabel('Shares per lot')).toHaveValue('87');
  await expect(dialog.getByLabel('Lower issue price (₹)')).toHaveValue('163.00');
  await expect(dialog.getByLabel('Upper issue price (₹)')).toHaveValue('172.00');
  await expect(dialog.getByLabel('Source / official URL (HTTPS)')).toHaveValue(url);
  const after = await (await page.request.get('/api/v1/snapshot')).json();
  expect(after.ipos.length).toBe(before.ipos.length);
  await dialog.getByLabel('Listing date', { exact: true }).fill('09/12/2026');
  await dialog.getByRole('button', { name: 'Save record' }).click();
  await expect(dialog).toHaveCount(0);
  const saved = (await (await page.request.get('/api/v1/snapshot')).json()).ipos.find((ipo: any) => !before.ipos.some((old: any) => old.id === ipo.id));
  expect(saved.company).toBe('Matangi Rubber');
  expect(saved.symbol).toBe('MATANGI');
  expect(saved.listing_date).toBe('2026-12-09');
});

test('failed import preserves manual entries and remains usable', async ({ page }) => {
  const dialog = page.getByRole('dialog');
  await dialog.getByLabel('Company name').fill('Manual company');
  await dialog.getByLabel('Opening date', { exact: true }).fill('01/12/2026');
  await page.route('**/api/v1/ipos/import-preview', route => route.fulfill({ status: 422, json: { detail: 'Could not reach IPOji. Enter details manually.' } }));
  await dialog.getByLabel('IPOji page link').fill(url);
  await dialog.getByRole('button', { name: 'Fill from link' }).click();
  await expect(dialog.getByRole('alert')).toContainText('Could not reach IPOji');
  await expect(dialog.getByLabel('Company name')).toHaveValue('Manual company');
  await expect(dialog.getByLabel('Opening date', { exact: true })).toHaveValue('01/12/2026');
  await expect(dialog.getByRole('button', { name: 'Save record' })).toBeEnabled();
});

test('missing dates stay blank, typing validates real dates and calendar mode stays editable on phones', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  const dialog = page.getByRole('dialog');
  const partial = structuredClone(preview);
  delete (partial.fields as any).listing_date;
  partial.missing_fields = ['listing_date'];
  await page.route('**/api/v1/ipos/import-preview', route => route.fulfill({ json: partial }));
  await dialog.getByLabel('IPOji page link').fill(url);
  await dialog.getByRole('button', { name: 'Fill from link' }).click();
  await expect(dialog.getByRole('status')).toContainText('Not available from the source: Listing date');
  const listing = dialog.getByLabel('Listing date', { exact: true });
  await expect(listing).toHaveValue('');
  await listing.fill('31/02/2027');
  await expect.poll(() => listing.evaluate((el: HTMLInputElement) => el.checkValidity())).toBe(false);
  await listing.fill('08/12/2026');
  await expect.poll(() => listing.evaluate((el: HTMLInputElement) => el.checkValidity())).toBe(true);
  await dialog.getByRole('button', { name: 'Use calendar for listing date' }).click();
  await expect(listing).toHaveAttribute('type', 'date');
  await listing.fill('2026-12-10');
  await dialog.getByRole('button', { name: 'Type date for listing date' }).click();
  await expect(listing).toHaveValue('10/12/2026');
  expect(await dialog.evaluate(el => el.scrollWidth <= el.clientWidth + 1)).toBe(true);
  await listing.scrollIntoViewIfNeeded();
  await page.screenshot({ path: 'artifacts/ipo-import-mobile.png' });
});
