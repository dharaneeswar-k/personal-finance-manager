import { expect, type Page } from '@playwright/test';
import { addExpense, login, noSidewaysScroll, shot, STACK, test, type } from './helpers';

const BUILT = STACK ?? 'http://localhost:5175';

async function fillExpense(page: Page, amount: string) {
  await page.getByRole('link', { name: 'Add a transaction' }).tap();
  await type(page, amount);
  await page.getByRole('group', { name: 'Category' }).getByRole('button', { name: 'Food' }).tap();
}

test('offline: entries wait on the phone and are saved once', async ({ page, context, errors }) => {
  await login(page);
  await fillExpense(page, '15');
  await context.setOffline(true);
  await page.getByRole('button', { name: 'Save expense' }).tap();
  await expect(page.getByText('Saved on this phone. I will send it when you are online.')).toBeVisible();
  await expect(page.getByText('1 entry waits on this phone.')).toBeVisible();
  await expect(page.getByText('Hi, Ravi')).toBeVisible();
  await noSidewaysScroll(page);
  await shot(page, 10, 'offline-home');
  await fillExpense(page, '25');
  await page.getByRole('button', { name: 'Save expense' }).tap();
  await expect(page.getByText('2 entries wait on this phone.')).toBeVisible();
  await context.setOffline(false);
  await expect(page.locator('.list a')).toHaveCount(2);
  await expect(page.locator('.offline')).toHaveCount(0);
  await page.reload();
  await expect(page.locator('.list a')).toHaveCount(2);
  errors.length = 0; // the browser reports the failed sends itself
});

test('the answer is lost after saving: still one entry', async ({ page, errors }) => {
  await login(page);
  let lose = true;
  await page.route('**/api/transactions', async (route) => {
    if (route.request().method() !== 'POST' || !lose) return route.continue();
    lose = false;
    await route.fetch(); // the server saved it
    return route.abort();
  });
  await fillExpense(page, '40');
  await page.getByRole('button', { name: 'Save expense' }).tap();
  await expect(page.locator('.list a')).toHaveCount(1);
  await expect(page.locator('.offline')).toHaveCount(0);
  await page.reload();
  await expect(page.locator('.list a')).toHaveCount(1);
  await expect(page.locator('.list a').first()).toContainText('₹40');
  errors.length = 0;
});

test('a page from something in between is not an answer: the entry waits, then is saved once', async ({ page, errors }) => {
  await login(page);
  let between = false;
  await page.route('**/api/**', (route) => {
    expect(route.request().headers()['ngrok-skip-browser-warning']).toBe('1');
    return between ? route.fulfill({ status: 200, contentType: 'text/html', body: '<!doctype html><p>Visit Site</p>' }) : route.continue();
  });
  await fillExpense(page, '35');
  between = true;
  await page.getByRole('button', { name: 'Save expense' }).tap();
  await expect(page.getByText('1 entry waits on this phone.')).toBeVisible();
  between = false;
  await page.evaluate(() => window.dispatchEvent(new Event('online')));
  await expect(page.locator('.offline')).toHaveCount(0);
  await expect(page.locator('.list a')).toHaveCount(1);
  await expect(page.locator('.list a').first()).toContainText('₹35');
  errors.length = 0;
});

test('an entry the server refuses is shown, not lost silently', async ({ page, context, errors }) => {
  await login(page);
  await fillExpense(page, '15');
  await context.setOffline(true);
  await page.getByRole('button', { name: 'Save expense' }).tap();
  await expect(page.getByText('1 entry waits')).toBeVisible();
  await page.evaluate(() => localStorage.setItem('to-send', localStorage.getItem('to-send')!.replace(/"accountId":\d+/, '"accountId":999999')));
  await context.setOffline(false);
  await expect(page.getByText(/An entry of ₹15 was not accepted/)).toBeVisible();
  await page.getByRole('button', { name: 'Remove it' }).tap();
  await expect(page.locator('.offline')).toHaveCount(0);
  errors.length = 0;
});

test('installed app: opens without a network with the last numbers, and forgets them at log out', async ({ page, context, errors, browserName }) => {
  test.skip(browserName === 'webkit', 'Playwright cannot switch the network off for a WebKit service worker');
  await page.goto(BUILT);
  await page.getByLabel('Username').fill('ravi');
  await page.getByLabel('Password').fill('test-password-1');
  await page.getByRole('button', { name: 'Log in' }).tap();
  await addExpense(page, '150');
  await page.evaluate(() => navigator.serviceWorker.ready);
  await expect.poll(() => page.evaluate(() => localStorage.getItem('last-data')?.includes('15000'))).toBe(true);
  await context.setOffline(true);
  await page.reload();
  await expect(page.getByText('You are offline. These are the last numbers I saw.')).toBeVisible();
  await expect(page.getByText('Hi, Ravi')).toBeVisible();
  await expect(page.getByText('₹150').first()).toBeVisible();
  await context.setOffline(false);
  await page.goto(`${BUILT}/settings`);
  await page.getByRole('button', { name: 'Log out' }).tap();
  await expect(page.getByLabel('Password')).toBeVisible();
  await expect.poll(() => page.evaluate(() => localStorage.getItem('last-data'))).toBeNull();
  await expect(page.locator('link[rel=manifest]')).toHaveAttribute('crossorigin', 'use-credentials');
  const manifest = await (await page.request.get(`${BUILT}/manifest.webmanifest`)).json();
  for (const icon of manifest.icons) expect((await page.request.get(BUILT + icon.src)).headers()['content-type']).toBe('image/png');
  errors.length = 0;
});

test('notifications: he is told to install the app first', async ({ page }) => {
  test.skip(!!STACK, 'with the service worker the switch is shown');
  await login(page);
  await page.goto('/settings/notifications');
  await expect(page.getByText('Put the app on your Home Screen first')).toBeVisible(); // no service worker while developing
});

test('a passkey logs in, and logins can be ended', async ({ page, context, browser, browserName, errors }) => {
  test.skip(browserName !== 'chromium', 'only Chromium can make a test passkey');
  const cdp = await context.newCDPSession(page);
  await cdp.send('WebAuthn.enable');
  await cdp.send('WebAuthn.addVirtualAuthenticator', { options: { protocol: 'ctap2', transport: 'internal', hasResidentKey: true, hasUserVerification: true, isUserVerified: true, automaticPresenceSimulation: true } });
  await login(page);
  await page.goto('/settings');
  await page.getByRole('link', { name: 'Password and logins' }).tap();
  await page.getByRole('button', { name: 'Add a passkey for this device' }).tap();
  await expect(page.getByText('Passkey added')).toBeVisible();
  await expect(page.getByRole('button', { name: /Remove passkey/ })).toHaveCount(1);

  const laptop = await browser.newContext({ baseURL: STACK ?? 'http://localhost:5174', ignoreHTTPSErrors: true, hasTouch: true });
  const other = await laptop.newPage();
  await login(other);
  await page.reload();
  await expect(page.getByText('This device', { exact: true })).toHaveCount(1);
  await noSidewaysScroll(page);
  await page.screenshot({ path: `e2e/screenshots/phase-10/safety-${test.info().project.name}.png`, fullPage: true, scale: 'css' });
  await page.getByRole('button', { name: /^Log out / }).tap();
  await expect(page.getByText('Logged out there')).toBeVisible();
  await other.goto('/');
  await expect(other.getByLabel('Password')).toBeVisible();
  await laptop.close();

  await page.goto('/settings');
  const before = (await context.cookies()).find((c) => c.name === 'money_session')?.value;
  await page.getByRole('button', { name: 'Log out' }).tap();
  await expect(page.getByLabel('Password')).toBeVisible();
  await shot(page, 10, 'login');
  await page.getByRole('button', { name: 'Use Face ID or a passkey' }).tap();
  await expect(page.getByRole('heading', { name: 'Settings' })).toBeVisible();
  expect((await context.cookies()).find((c) => c.name === 'money_session')?.value).not.toBe(before);
  await page.goto('/');
  await expect(page.getByText('Hi, Ravi')).toBeVisible();

  await page.goto('/settings/safety');
  await page.getByRole('button', { name: /Remove passkey/ }).tap();
  await expect(page.getByText('Passkey removed')).toBeVisible();
  await page.goto('/settings');
  await page.getByRole('button', { name: 'Log out' }).tap();
  await page.getByRole('button', { name: 'Use Face ID or a passkey' }).tap();
  await expect(page.getByRole('alert')).toContainText('This passkey is not known here');
  errors.length = 0;
});

test('a smaller size fits more, stays after opening again, and can go back', async ({ page, browserName }) => {
  await login(page);
  const width = () => page.evaluate(() => document.documentElement.clientWidth);
  expect(await width()).toBe(390);
  await page.goto('/settings');
  const size = page.getByRole('switch', { name: /Smaller text and cards/ });
  await size.tap();
  expect(await width()).toBe(433);
  await shot(page, 10, 'small-settings');
  for (const [path, name] of [['/', 'home'], ['/add', 'add'], ['/history', 'history'], ['/budgets', 'budgets'], ['/reports', 'reports'], ['/plan', 'dues'], ['/worth', 'worth'], ['/investments', 'investments']]) {
    await page.goto(path);
    await page.waitForLoadState('networkidle');
    expect(await width()).toBe(433);
    await noSidewaysScroll(page);
    await shot(page, 10, `small-${name}`);
  }
  await page.goto('/settings');
  await expect(size).toBeChecked();
  if (browserName === 'webkit') {
    // Playwright forgets the zoom in Safari's engine and would touch the row below. This is the finger's place on the glass.
    await size.scrollIntoViewIfNeeded();
    const [x, y] = await size.evaluate((e) => { const r = e.getBoundingClientRect(), zoom = window.visualViewport!.scale; return [(r.x + r.width / 2) * zoom, (r.y + r.height / 2) * zoom]; });
    await page.touchscreen.tap(x!, y!);
  } else await size.tap();
  await expect(size).not.toBeChecked();
  expect(await width()).toBe(390);
});
