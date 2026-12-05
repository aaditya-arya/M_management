import { test, expect } from '@playwright/test';
import type { Cookie } from '@playwright/test';

let cookies: Cookie[] = [];
test.beforeAll(async ({ request }) => {
  const login = await request.post('/api/v1/auth/login', { data: { email: 'admin@ipoledger.demo', password: 'LedgerDemo!2026' } });
  expect(login.ok()).toBe(true);
  cookies = (await request.storageState()).cookies;
});

test.beforeEach(async ({ page, context }) => {
  await context.addCookies(cookies);
  await page.goto('/');
  await expect(page.locator('main h1')).toHaveText('Overview');
});

test('workspace fills the viewport without an outer frame while records and navigation scroll independently', async ({ page }) => {
  await page.setViewportSize({ width: 1918, height: 919 });
  const frame = await page.locator('.app-shell').boundingBox();
  expect(frame).toEqual({ x: 0, y: 0, width: 1918, height: 919 });
  await expect(page.locator('.app-shell')).toHaveCSS('border-top-width', '0px');
  await expect(page.locator('.app-shell')).toHaveCSS('border-radius', '0px');
  await expect(page.locator('.app-shell')).toHaveCSS('box-shadow', 'none');
  expect(await page.evaluate(() => document.documentElement.scrollHeight <= innerHeight)).toBe(true);
  const header = await page.locator('.topbar').boundingBox();
  await page.locator('main').evaluate(el => el.scrollTop = el.scrollHeight);
  expect(await page.locator('main').evaluate(el => el.scrollTop)).toBeGreaterThan(0);
  expect(await page.locator('.topbar').boundingBox()).toEqual(header);
  const collapse = page.getByRole('button', { name: 'Collapse sidebar', exact: true });
  await expect(collapse).toBeVisible();
  const control = await collapse.boundingBox();
  expect(control!.y + control!.height).toBeLessThan(frame!.y + frame!.height);
  await page.getByRole('link', { name: 'Ledger home' }).click();
  await expect.poll(() => page.locator('main').evaluate(el => el.scrollTop)).toBe(0);
  await expect(page.locator('.page-heading p')).toHaveCount(0);
  await page.screenshot({ path: 'artifacts/web-fullscreen-desktop.png', animations: 'disabled' });
});

test('Ctrl+B toggles and remembers the sidebar and the mouse control also expands it', async ({ page }) => {
  const shell = page.locator('.app-shell');
  await page.getByLabel('Search workspace', { exact: true }).focus();
  await page.keyboard.press('Control+b');
  await expect(shell).toHaveClass(/collapsed/);
  await expect(page.locator('.sidebar')).toHaveCSS('width', '64px');
  await page.reload();
  await expect(page.locator('main h1')).toHaveText('Overview');
  await expect(shell).toHaveClass(/collapsed/);
  await page.locator('.sidebar').getByRole('button', { name: 'Expand sidebar', exact: true }).click();
  await expect(shell).not.toHaveClass(/collapsed/);
  await page.keyboard.press('Control+b');
  await expect(shell).toHaveClass(/collapsed/);
  await page.keyboard.press('Control+b');
  await expect(shell).not.toHaveClass(/collapsed/);
});

test('logo returns home with pointer and keyboard, without breaking browser history', async ({ page }) => {
  await page.getByRole('navigation', { name: 'Workspace pages' }).getByRole('button', { name: 'Reports', exact: true }).click();
  await page.getByRole('link', { name: 'Ledger home' }).focus();
  await page.keyboard.press('Enter');
  await expect(page.locator('main h1')).toHaveText('Overview');
  await expect(page.locator('main h1')).toBeFocused();
  await expect(page.locator('main h1')).toHaveCSS('outline-style', 'none');
  await page.getByRole('link', { name: 'Ledger home' }).focus();
  await expect(page.getByRole('link', { name: 'Ledger home' })).toHaveCSS('outline-style', 'solid');
  await expect(page).toHaveURL(/#overview$/);
  await page.goBack();
  await expect(page.locator('main h1')).toHaveText('Reports');
  await page.getByRole('link', { name: 'Ledger home' }).click();
  await expect(page.locator('main h1')).toHaveText('Overview');
});

test('short screens and large text retain full viewport coverage and sidebar controls', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 614 });
  await page.evaluate(() => document.documentElement.style.fontSize = '20px');
  const nav = page.getByRole('navigation', { name: 'Workspace pages' });
  await nav.getByRole('button', { name: 'Reports', exact: true }).scrollIntoViewIfNeeded();
  await expect(nav.getByRole('button', { name: 'Reports', exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Collapse sidebar', exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Sign out', exact: true })).toBeVisible();
  expect(await page.locator('main').evaluate(el => el.scrollWidth <= el.clientWidth)).toBe(true);
  expect(await page.locator('.app-shell').boundingBox()).toEqual({ x: 0, y: 0, width: 1280, height: 614 });
  await page.screenshot({ path: 'artifacts/web-fullscreen-large-text.png', animations: 'disabled' });
});

test('phone sidebar can hide and reopen while page navigation stays reachable', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 568 });
  await page.keyboard.press('Control+b');
  await expect(page.locator('.sidebar')).toBeHidden();
  await page.getByRole('button', { name: 'Expand sidebar', exact: true }).click();
  await expect(page.locator('.sidebar')).toBeVisible();
  await page.getByLabel('Go to page').selectOption('Reports');
  await expect(page.locator('main h1')).toHaveText('Reports');
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  const frame = await page.locator('.app-shell').boundingBox();
  expect(frame).toEqual({ x: 0, y: 0, width: 320, height: 568 });
  await expect(page.locator('.app-shell')).toHaveCSS('border-radius', '0px');
  await page.screenshot({ path: 'artifacts/web-fullscreen-phone.png', animations: 'disabled' });
});
