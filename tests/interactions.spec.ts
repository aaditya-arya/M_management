import { test, expect } from '@playwright/test';

test.beforeEach(async ({ page }) => {
  await page.goto('/');
  await page.getByRole('button', { name: 'Open demo workspace' }).click();
  await expect(page.getByRole('heading', { name: 'Your capital, in perspective.' })).toBeVisible();
});

test('Ledger branding and button press, hover and keyboard focus are consistent', async ({ page }) => {
  await expect(page).toHaveTitle(/^Ledger /);
  await expect(page.locator('.sidebar .brand')).toHaveText('LedgerCAPITAL, CONSIDERED.');
  await expect(page.locator('.liquid-capital-card')).toContainText('LEDGER');
  const button = page.getByRole('button', { name: 'Add record', exact: true });
  await button.hover();
  await expect.poll(() => button.evaluate(el => new DOMMatrix(getComputedStyle(el).transform).m42)).toBeLessThan(0);
  const bounds = (await button.boundingBox())!;
  await page.mouse.move(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2);
  await page.mouse.down();
  await expect.poll(() => button.evaluate(el => new DOMMatrix(getComputedStyle(el).transform).m42)).toBeGreaterThan(0);
  await page.screenshot({ path: 'artifacts/ledger-button-pressed.png' });
  await page.mouse.up();
  await page.keyboard.press('Escape');
  await page.keyboard.press('Tab');
  await button.focus();
  await expect(button).toBeFocused();
  await expect.poll(() => button.evaluate(el => getComputedStyle(el).outlineStyle)).toBe('solid');
});

test('menus dismiss outside and Escape; dialog edges retain the form', async ({ page }) => {
  const add = page.getByRole('button', { name: 'Add record', exact: true });
  await add.click();
  await expect(add).toHaveAttribute('aria-expanded', 'true');
  await page.getByRole('heading', { name: 'Your capital, in perspective.' }).click();
  await expect(add).toHaveAttribute('aria-expanded', 'false');
  await add.click();
  await page.keyboard.press('Escape');
  await expect(add).toHaveAttribute('aria-expanded', 'false');
  await add.click();
  await page.locator('#add-record-menu').getByRole('button', { name: 'Participant', exact: true }).click();
  const dialog = page.getByRole('dialog');
  await expect(dialog.getByLabel('Full name')).toBeVisible();
  await dialog.click({ position: { x: 1, y: 100 } });
  await expect(dialog).toBeVisible();
  await page.mouse.click(4, 4);
  await expect(dialog).toHaveCount(0);
});

test('refresh shows progress, prevents repeated clicks and returns to ready', async ({ page }) => {
  const snapshot = await (await page.request.get('/api/v1/snapshot')).json();
  let finish!: () => void;
  const pending = new Promise<void>(resolve => { finish = resolve; });
  let requests = 0;
  await page.route('**/api/v1/snapshot', async route => {
    requests++;
    await pending;
    await route.fulfill({ json: snapshot });
  });
  const refresh = page.getByRole('button', { name: 'Refresh records', exact: true });
  try {
    await refresh.click();
    await expect(refresh).toBeDisabled();
    await expect(refresh).toHaveAttribute('aria-busy', 'true');
    await refresh.evaluate((el: HTMLButtonElement) => el.click());
    await expect.poll(() => requests).toBe(1);
  } finally { finish(); }
  await expect(refresh).toBeEnabled();
  await expect(refresh).toHaveAttribute('aria-busy', 'false');
});

test('reduced motion, mobile dialog and eight-character passwords work', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.locator('.sidebar').getByRole('button', { name: 'Settings & preferences' }).click();
  await page.getByRole('button', { name: 'Create participant login' }).click();
  const dialog = page.getByRole('dialog');
  const password = dialog.getByLabel('Initial password (8+ characters)');
  await password.fill('abcdefgh');
  expect(await password.evaluate((el: HTMLInputElement) => el.validity.tooShort)).toBe(false);
  expect(await dialog.evaluate(el => getComputedStyle(el).animationName)).toBe('none');
  const save = dialog.getByRole('button', { name: 'Save record' });
  await save.hover();
  expect(await save.evaluate(el => getComputedStyle(el).transform)).toBe('none');
  await page.screenshot({ path: 'artifacts/ledger-mobile-dialog.png' });
  await page.keyboard.press('Escape');
  await page.getByRole('button', { name: 'Switch to dark mode' }).click();
  const textColor = await page.locator('.detail-list dd').first().evaluate(el => getComputedStyle(el).color);
  expect(Number(textColor.match(/\d+/)?.[0])).toBeGreaterThan(150);
  await page.screenshot({ path: 'artifacts/ledger-dark-settings.png', fullPage: true });
});

test('failed sign out keeps the workspace open and explains the error', async ({ page }) => {
  await page.route('**/api/v1/auth/logout', route => route.fulfill({ status: 503, json: { detail: 'Please retry signing out.' } }));
  await page.getByRole('button', { name: 'Sign out', exact: true }).click();
  await expect(page.getByRole('alert')).toContainText('Please retry signing out.');
  await expect(page.getByRole('heading', { name: 'Your capital, in perspective.' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Sign out', exact: true })).toBeEnabled();
});
