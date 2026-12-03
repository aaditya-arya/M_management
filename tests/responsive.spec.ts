import { test, expect } from '@playwright/test';
import type { Cookie } from '@playwright/test';

let cookies: Cookie[] = [];
test.beforeAll(async ({ request }) => {
  const login = await request.post('http://127.0.0.1:5180/api/v1/auth/login', { data: { email: 'admin@ipoledger.demo', password: 'LedgerDemo!2026' } });
  expect(login.ok()).toBeTruthy();
  cookies = (await request.storageState()).cookies;
});
test.beforeEach(async ({ context, page }) => {
  await context.addCookies(cookies);
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Your capital, in perspective.' })).toBeVisible();
});

const screens = [
  { name: 'small-phone', width: 320, height: 568 }, { name: 'phone', width: 390, height: 844 },
  { name: 'large-phone', width: 430, height: 932 }, { name: 'phone-landscape', width: 844, height: 390 },
  { name: 'small-tablet', width: 600, height: 960 }, { name: 'tablet', width: 768, height: 1024 },
  { name: 'tablet-landscape', width: 1024, height: 768 }, { name: 'desktop', width: 1440, height: 900 },
];

async function expectNoPageOverflow(page: import('@playwright/test').Page) {
  const dimensions = await page.evaluate(() => ({ scroll: document.documentElement.scrollWidth, viewport: window.innerWidth }));
  expect(dimensions.scroll).toBeLessThanOrEqual(dimensions.viewport + 1);
  const escaped = await page.locator('main .fluid-panel, main .panel, main .person-card, main .ipo-card, main .summary-strip, main .overview-glance-strip').evaluateAll(elements => elements
    .filter(element => { const r = element.getBoundingClientRect(); return r.width > 0 && (r.right > innerWidth + 1 || r.left < -1); })
    .map(element => `${element.className}: ${Math.round(element.getBoundingClientRect().right)}`));
  expect(escaped).toEqual([]);
}

test('all primary screens fit phones, tablets, desktop and landscape', async ({ page }) => {
  test.setTimeout(180000);
  const routes = ['Overview', 'People', 'IPOs', 'Applications', 'Capital Management', 'Investments & Shares', 'Profit & Loss', 'Settlements', 'Transactions', 'Reports', 'Settings & preferences'];
  for (const screen of screens) {
    await page.setViewportSize(screen);
    for (const route of routes) {
      await page.locator('.sidebar').getByRole('button', { name: route, exact: true }).click();
      await expect(page.locator('main h1')).toHaveText(route === 'Overview' ? 'Your capital, in perspective.' : route === 'Settings & preferences' ? 'Settings' : route);
      await expectNoPageOverflow(page);
    }
    await page.locator('.sidebar').getByRole('button', { name: 'Overview', exact: true }).click();
    if (['small-phone', 'tablet', 'phone-landscape', 'desktop'].includes(screen.name)) await page.screenshot({ path: `artifacts/responsive-${screen.name}.png`, fullPage: true, animations: 'disabled' });
  }
});

test('large text and narrow layouts retain ledger controls and form actions', async ({ page }) => {
  test.setTimeout(60000);
  await page.setViewportSize({ width: 360, height: 640 });
  await page.evaluate(() => document.documentElement.style.fontSize = '24px');
  await expectNoPageOverflow(page);
  await page.locator('.sidebar').getByRole('button', { name: 'Transactions', exact: true }).click();
  await expectNoPageOverflow(page);
  await page.getByRole('button', { name: 'Filters', exact: true }).click();
  await expect(page.getByLabel('Ledger account', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Add record', exact: true }).click();
  await page.getByRole('button', { name: 'Capital movement', exact: true }).click();
  const dialog = page.getByRole('dialog');
  await dialog.getByLabel('Bank / document reference').fill('RESPONSIVE-CHECK-NO-SAVE');
  const save = dialog.getByRole('button', { name: 'Confirm and save', exact: true });
  await save.scrollIntoViewIfNeeded();
  await expect(save).toBeVisible();
  const bounds = await save.boundingBox();
  expect(bounds!.x).toBeGreaterThanOrEqual(0);
  expect(bounds!.x + bounds!.width).toBeLessThanOrEqual(361);
  await dialog.getByRole('button', { name: 'Close dialog' }).click();
});

test('landscape dialogs and expanded ledger remain contained in dark mode', async ({ page }) => {
  await page.setViewportSize({ width: 844, height: 390 });
  await page.getByRole('button', { name: 'Toggle color theme' }).click();
  await page.locator('.sidebar').getByRole('button', { name: 'Transactions', exact: true }).click();
  await page.locator('.ledger-record-main').first().click();
  await expectNoPageOverflow(page);
  await page.getByRole('button', { name: 'Add record', exact: true }).click();
  await page.getByRole('button', { name: 'Participant', exact: true }).click();
  await expect(page.getByRole('dialog').getByRole('button', { name: 'Save record' })).toBeVisible();
  await page.screenshot({ path: 'artifacts/responsive-landscape-dialog.png', animations: 'disabled' });
});

test('entry actions stay within the visible viewport when a keyboard reduces it', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.getByRole('button', { name: 'Add record', exact: true }).click();
  await page.getByRole('button', { name: 'Participant', exact: true }).click();
  await page.evaluate(() => {
    Object.defineProperty(window.visualViewport!, 'height', { configurable: true, value: 310 });
    Object.defineProperty(window.visualViewport!, 'offsetTop', { configurable: true, value: 30 });
    window.visualViewport!.dispatchEvent(new Event('resize'));
  });
  const dialog = page.getByRole('dialog');
  await expect.poll(async () => (await dialog.boundingBox())!.height).toBeLessThanOrEqual(310);
  const save = await dialog.getByRole('button', { name: 'Save record' }).boundingBox();
  expect(save!.y).toBeGreaterThanOrEqual(30);
  expect(save!.y + save!.height).toBeLessThanOrEqual(340);
  const closeButton = dialog.getByRole('button', { name: 'Close dialog' });
  await expect.poll(async () => (await closeButton.boundingBox())!.width).toBeGreaterThanOrEqual(44);
  const close = await closeButton.boundingBox();
  expect(close!.width).toBeGreaterThanOrEqual(44);
  expect(close!.height).toBeGreaterThanOrEqual(44);
});


test('Android download provides the real release and workspace address on phone', async ({ page }) => {
  await page.setViewportSize({width:390,height:844});
  await page.emulateMedia({reducedMotion:'reduce'});
  await page.getByRole('button',{name:'Get the Android app',exact:true}).click();
  const dialog=page.getByRole('dialog');
  await expect(dialog.getByRole('link',{name:'Download Android app'})).toHaveAttribute('href',/^https:\/\/github.com\/aaditya-arya\/M_management\/releases\/download\//);
  await expect(dialog.getByText('Ledger for Android',{exact:true})).toBeVisible();
  await expect(dialog.getByRole('link',{name:'Open GitHub release page'})).toHaveAttribute('href',/^https:\/\/github.com\/aaditya-arya\/M_management\/releases\/tag\/android-v/);
  await page.route('https://github.com/aaditya-arya/M_management/releases/download/**', route => route.fulfill({
    status:200, contentType:'application/vnd.android.package-archive',
    headers:{'Content-Disposition':'attachment; filename="download-check.apk"'}, body:'Download flow fixture'
  }));
  const downloadPromise=page.waitForEvent('download');
  await dialog.getByRole('link',{name:'Download Android app',exact:true}).click();
  const download=await downloadPromise;
  expect(download.suggestedFilename()).toBe('download-check.apk');
  await download.cancel();
  await expect(dialog.getByRole('status').filter({hasText:'Download requested.'})).toBeVisible();
  await expect(dialog.locator('.workspace-address')).toContainText('http://127.0.0.1:5180');
  expect(await dialog.evaluate(element=>getComputedStyle(element).animationName)).toBe('none');
  await page.screenshot({path:'artifacts/android-install-web.png',animations:'disabled'});
});

test('Android installation instructions are available before sign in', async ({ context,page }) => {
  await context.clearCookies();
  await page.goto('/');
  await page.getByRole('button',{name:'Get the Android app',exact:true}).click();
  await expect(page.getByRole('dialog').getByRole('link',{name:'Download Android app'})).toBeVisible();
  await page.goto('/?download=android');
  await expect(page.getByRole('dialog').getByText('Ledger for Android',{exact:true})).toBeVisible();
});


test('submission prevents accidental edits and dismissal and reports a failed save', async ({page})=>{
  let complete!:()=>void;
  const pending=new Promise<void>(resolve=>complete=resolve);
  await page.route('**/api/v1/people',async route=>{
    await pending;
    await route.fulfill({status:500,contentType:'application/json',body:JSON.stringify({detail:'Could not save. Please try again.'})});
  });
  await page.getByRole('button',{name:'Add record',exact:true}).click();
  await page.getByRole('button',{name:'Participant',exact:true}).click();
  const dialog=page.getByRole('dialog');
  await dialog.getByLabel('Full name',{exact:true}).fill('UI check - no saved record');
  await dialog.getByRole('button',{name:'Save record',exact:true}).click();
  try {
    await expect(dialog.getByRole('button',{name:/^Saving/})).toBeDisabled();
    await expect(dialog.getByLabel('Full name',{exact:true})).toBeDisabled();
    await expect(dialog.getByRole('button',{name:'Close dialog'})).toBeDisabled();
    await page.keyboard.press('Escape');
    await expect(dialog).toBeVisible();
  } finally { complete(); }
  await expect(dialog.getByRole('alert')).toContainText('Could not save. Please try again.');
  await expect(dialog.getByRole('button',{name:'Save record',exact:true})).toBeEnabled();
  await expect(page.locator('.toast')).toHaveCount(0);
});
