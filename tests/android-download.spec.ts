import { test, expect } from '@playwright/test';

const release = {
  version: '0.3.1', url: '/downloads/Ledger-0.3.1-testing.apk',
  sourceUrl: 'https://github.com/aaditya-arya/M_management/releases/download/android-v0.3.1-testing/Ledger-0.3.1-testing.apk',
  sha256: 'a'.repeat(64), sizeBytes: 62672880, minimumAndroid: '9',
};

test.beforeEach(async ({ page }) => {
  await page.route('**/api/v1/**', route => route.fulfill({ status: 401, json: { detail: 'Sign in' } }));
  await page.route('**/api/v1/health', route => route.fulfill({ json: { status: 'ok', demo: false } }));
});

test('Android download starts from this website without visiting GitHub', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.route('**/android-release.json', route => route.fulfill({ json: release }));
  await page.route('**/downloads/*.apk', route => route.fulfill({
    contentType: 'application/vnd.android.package-archive',
    headers: { 'Content-Disposition': 'attachment; filename="Ledger-0.3.1-testing.apk"' }, body: 'APK flow fixture',
  }));
  const githubRequests: string[] = [];
  page.on('request', request => { if (new URL(request.url()).hostname === 'github.com') githubRequests.push(request.url()); });
  await page.goto('/?download=android');
  const dialog = page.getByRole('dialog');
  const link = dialog.getByRole('link', { name: 'Download Android app', exact: true });
  await expect(link).toHaveAttribute('href', release.url);
  await expect(link).toHaveAttribute('download', '');
  const downloaded = page.waitForEvent('download');
  await link.click();
  const apk = await downloaded;
  expect(apk.suggestedFilename()).toBe('Ledger-0.3.1-testing.apk');
  expect(await apk.failure()).toBeNull();
  expect(githubRequests).toEqual([]);
  await expect(dialog.getByRole('link', { name: 'Download from GitHub instead' })).toHaveAttribute('href', release.sourceUrl);
  await expect(dialog.getByText('Download requested.', { exact: false })).toBeVisible();
  await page.screenshot({ path: 'artifacts/android-download-cdn.png', fullPage: true });
});

test('invalid download metadata shows an error and no download button', async ({ page }) => {
  await page.route('**/android-release.json', route => route.fulfill({ json: { ...release, url: '//untrusted.example/app.apk' } }));
  await page.goto('/?download=android');
  await expect(page.getByRole('alert')).toContainText('The Android release could not be verified.');
  await expect(page.getByRole('link', { name: 'Download Android app', exact: true })).toHaveCount(0);
});

test('unavailable release manifest explains the failure', async ({ page }) => {
  await page.route('**/android-release.json', route => route.fulfill({ status: 503 }));
  await page.goto('/?download=android');
  await expect(page.getByRole('alert')).toContainText('The Android download is unavailable.');
});

test('a changed testing certificate explains the installation limit', async ({ page }) => {
  await page.route('**/android-release.json', route => route.fulfill({ json: {
    ...release, requiresFreshInstall: true,
    installationNote: 'Testing certificate changed. Confirm your records are synced before removing the older app.',
  } }));
  await page.goto('/?download=android');
  await expect(page.getByRole('note')).toContainText('Testing certificate changed.');
  await expect(page.getByText('Compatible builds update in place', { exact: false })).toHaveCount(0);
});
