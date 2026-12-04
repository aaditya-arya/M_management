import { test, expect, type Page } from '@playwright/test';
import type { Cookie } from '@playwright/test';

const sessions: { admin: Cookie[]; participant: Cookie[] } = { admin: [], participant: [] };
test.beforeAll(async ({ request }) => {
  for (const role of ['admin', 'participant'] as const) {
    const login = await request.post('/api/v1/auth/login', { headers: { 'X-Requested-With': 'IPO-Ledger' }, data: role === 'admin' ? { email: 'admin@ipoledger.demo', password: 'LedgerDemo!2026' } : { email: 'priya@ipoledger.demo', password: 'Participant!2026' } });
    expect(login.ok()).toBe(true);
    sessions[role] = (await request.storageState()).cookies;
  }
});

async function signIn(page: Page, participant = false) {
  await page.context().addCookies(sessions[participant ? 'participant' : 'admin']);
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Overview' })).toBeVisible();
}

test('guide explains the full workflow and retains the step when returning from a screen', async ({ page }) => {
  await signIn(page);
  await page.getByRole('button', { name: 'Open workflow guide', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Workflow guide', exact: true })).toBeVisible();
  const steps = page.getByRole('navigation', { name: 'Workflow steps' });
  await expect(steps.getByRole('button')).toHaveCount(9);
  await expect(page.getByRole('button', { name: 'Previous step' })).toBeDisabled();
  await steps.getByRole('button', { name: '5 Allotment & returns' }).click();
  await expect(page.locator('#workflow-instructions')).toContainText('Only a verified capital return reduces');
  await page.getByRole('button', { name: 'Open Applications', exact: true }).click();
  await expect(page).toHaveURL(/#applications$/);
  await page.goBack();
  await expect(page.getByRole('heading', { name: 'Allotment & returns', exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Next step' }).click();
  await expect(page.getByRole('heading', { name: 'Sale & bank receipt', exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Open Investments', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Investments & Shares', exact: true })).toBeVisible();
});

test('screen navigation survives reload and browser Back and Forward', async ({ page }) => {
  await signIn(page);
  const nav = page.getByRole('navigation', { name: 'Workspace pages' });
  await nav.getByRole('button', { name: 'People', exact: true }).click();
  await page.goBack();
  await expect(page.getByRole('heading', { name: 'Overview' })).toBeVisible();
  await page.goForward();
  await expect(page.getByRole('heading', { name: 'People', exact: true })).toBeFocused();
  await nav.getByRole('button', { name: 'Reports', exact: true }).click();
  await page.reload();
  await expect(page.getByRole('heading', { name: 'Reports', exact: true })).toBeVisible();
  await page.goBack();
  await expect(page.getByRole('heading', { name: 'People', exact: true })).toBeVisible();
  await page.goForward();
  await expect(page.getByRole('heading', { name: 'Reports', exact: true })).toBeVisible();
  await page.goto('/#unknown-screen');
  await expect(page.getByRole('heading', { name: 'Overview' })).toBeVisible();
});

test('phone guide remains reachable with readable controls and no horizontal overflow', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 800 });
  await signIn(page);
  await page.getByRole('button', { name: 'Open workflow guide', exact: true }).click();
  await page.getByRole('navigation', { name: 'Workflow steps' }).getByRole('button', { name: '9 Reports & access' }).click();
  await expect(page.getByRole('button', { name: 'Next step' })).toBeDisabled();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  await page.getByRole('button', { name: 'Toggle color theme', exact: true }).click();
  await page.screenshot({ path: 'artifacts/workflow-guide-mobile.png', fullPage: true });
  await page.getByRole('button', { name: 'Open Reports', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Reports', exact: true })).toBeVisible();
  await page.getByLabel('Go to page').selectOption('Capital Management');
  await expect(page.getByRole('heading', { name: 'Capital Management', exact: true })).toBeVisible();
});

test('participants get a read-only guide without administrator entry actions', async ({ page }) => {
  await signIn(page, true);
  await page.getByRole('button', { name: 'Open workflow guide', exact: true }).click();
  await expect(page.getByRole('navigation', { name: 'Workflow steps' }).getByRole('button')).toHaveCount(3);
  await expect(page.locator('#workflow-instructions')).toContainText('Your account is read only');
  await expect(page.getByRole('button', { name: 'Add record', exact: true })).toHaveCount(0);
  await page.getByRole('button', { name: 'Open Applications', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Applications', exact: true })).toBeVisible();
});
