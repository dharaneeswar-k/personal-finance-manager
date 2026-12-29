import { readFile } from 'node:fs/promises';
import { expect, type Page } from '@playwright/test';
import { addExpense, API_ROOT, login, noSidewaysScroll, PASSWORD, sender, setClock, setLimit, test } from './helpers';

const full = (page: Page, name: string) => page.screenshot({ path: `e2e/screenshots/phase-20/${name}-${test.info().project.name}.png`, fullPage: true, scale: 'css' });
const row = (page: Page, name: RegExp) => page.getByRole('link', { name });

test('the first setup: balances, salary, a bill, the limit it works out, and what he skips', async ({ page }) => {
  await login(page);
  await full(page, 'home-new');
  await row(page, /Set up your app/).tap();
  await expect(page.locator('.card')).toContainText('0 of 8 done');
  await full(page, 'setup');
  await page.getByRole('link', { name: 'Start' }).tap();

  await page.getByLabel('ICICI').fill('24,000');
  await page.getByLabel('Cash').fill('500');
  await noSidewaysScroll(page);
  await full(page, 'setup-balances');
  await page.getByRole('button', { name: 'Save and go on' }).tap();

  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Your salary');
  await page.getByRole('button', { name: 'Save and go on' }).tap();
  await expect(page.getByRole('alert')).toHaveText('Type what comes to your bank, after tax.');
  await page.getByLabel('What comes to your bank').fill('32000');
  await page.getByLabel('Next salary on').fill('2027-02-01');
  await full(page, 'setup-salary');
  await page.getByRole('button', { name: 'Save and go on' }).tap();

  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Rent, bills and EMIs');
  await full(page, 'setup-bills');
  await row(page, /^Rent/).tap();
  await expect(page.getByLabel('Name')).toHaveValue('Rent');
  await page.getByLabel('Amount').fill('8000');
  await page.getByLabel('Next date').fill('2027-02-05');
  await page.getByRole('group', { name: 'Category' }).getByRole('button', { name: 'Bills' }).tap();
  await page.getByRole('button', { name: 'Save bill' }).tap();
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Rent, bills and EMIs'); // back where he was
  await expect(row(page, /Rent.*₹8,000/)).toBeVisible();
  await page.getByRole('button', { name: 'That is all' }).tap();

  // 32,000 − 8,000 = 24,000 for the 28 days of February: ₹857 a day.
  await expect(page.getByText('₹857 a day for 28 days')).toBeVisible();
  await expect(page.getByLabel('What you can spend in a day')).toHaveValue('857');
  await noSidewaysScroll(page);
  await full(page, 'setup-limit');
  await page.getByLabel('What you can spend in a day').fill('600');
  await page.getByRole('button', { name: 'Save and go on' }).tap();

  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Open it with your face');
  await full(page, 'setup-face');
  await page.getByRole('button', { name: 'I do not need this' }).tap();
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Reminders');
  await page.goto('/setup');
  await expect(page.locator('.card')).toContainText('4 of 8 done');
  await expect(row(page, /Open it with your face.*Skipped/)).toBeVisible();
  await noSidewaysScroll(page);
  await full(page, 'setup-half');
  await page.goto('/');
  await expect(row(page, /Set up your app/)).toHaveCount(0);
  await expect(page.locator('.card .big')).toHaveText('₹600');
  await expect(page.locator('.account', { hasText: 'ICICI' })).toContainText('₹24,000');
});

test('Settings is one short page, and each row says what is set', async ({ page }) => {
  await login(page);
  await setLimit(page, '600');
  await page.goto('/settings');
  await expect(row(page, /Daily limit/)).toContainText('₹600');
  await expect(row(page, /^Bank SMS/)).toContainText('Not set up');
  await expect(row(page, /^Backup/)).toContainText('None yet');
  await expect(page.getByRole('switch', { name: /Smaller text and cards/ })).toBeVisible();
  await noSidewaysScroll(page);
  await full(page, 'settings');
  for (const [name, title] of [['Daily limit', 'Daily limit'], ['Accounts', 'Accounts'], ['Categories and income', 'Categories'], ['Favourites', 'Favourites'], ['Shops I know', 'Shops I know'],
    ['Bank SMS', 'bank SMS'], ['Import a file or note', 'Import'], ['Notifications', 'Notifications'], ['Password and logins', 'Password and logins'], ['Backup', 'Backup']] as const) {
    await page.getByRole('link', { name: new RegExp(`^${name}`) }).tap();
    await expect(page.getByRole('heading', { level: 1 })).toContainText(title);
    await page.waitForLoadState('networkidle');
    await noSidewaysScroll(page);
    await full(page, `settings-${title.toLowerCase().replaceAll(' ', '-')}`);
    await page.getByRole('link', { name: 'Back' }).or(page.getByRole('button', { name: 'Back' })).first().tap();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('Settings');
  }
});

test('a backup is saved, everything is changed, and the backup brings it back', async ({ page, errors }) => {
  await login(page);
  await addExpense(page, '150');
  await page.goto('/settings/backup');
  await expect(page.getByText('No backup yet')).toBeVisible();
  await page.getByLabel('Your password').fill('wrong');
  await page.getByRole('button', { name: 'Make a backup' }).tap();
  await expect(page.getByRole('alert')).toContainText('password');
  await page.getByLabel('Your password').fill(PASSWORD);
  await page.getByRole('button', { name: 'Make a backup' }).tap();
  await expect(page.getByText('Your backup is ready')).toBeVisible();
  const [download] = await Promise.all([page.waitForEvent('download'), page.getByRole('button', { name: 'Save the file' }).tap()]);
  expect(download.suggestedFilename()).toBe('money-2027-01-10.moneybackup');
  const file = await readFile(await download.path());
  expect(file.includes('Food')).toBe(false); // nothing in it can be read
  await expect(page.getByText('Last backup: Today')).toBeVisible();
  await full(page, 'backup-made');

  await addExpense2(page);
  await page.goto('/settings/backup');
  await page.getByLabel('Backup file').setInputFiles({ name: 'money-2027-01-10.moneybackup', mimeType: 'application/octet-stream', buffer: file });
  await page.getByLabel('The password you had then').fill('not this one');
  await page.getByRole('button', { name: 'Open it' }).tap();
  await expect(page.getByRole('alert')).toBeVisible();
  await page.getByLabel('The password you had then').fill(PASSWORD);
  await page.getByRole('button', { name: 'Open it' }).tap();
  await expect(page.getByText('1 entry, the last on 10 Jan')).toBeVisible();
  await expect(page.getByText('also your 2 entries')).toBeVisible();
  await noSidewaysScroll(page);
  await full(page, 'backup-put-back');
  await page.getByRole('button', { name: 'Replace everything with this' }).tap();
  await expect(page.getByText('Hi, Ravi')).toBeVisible();
  await expect(page.locator('.account', { hasText: 'Cash' })).toContainText('−₹150');
  await page.goto('/history');
  await expect(page.getByText('₹99')).toHaveCount(0);
  expect(errors.splice(0).filter((e) => !e.includes('400'))).toEqual([]); // the two wrong passwords
});

async function addExpense2(page: Page) {
  await page.goto('/');
  await addExpense(page, '99', 'Fun');
}

test('the nightly copy: his own script with a key that only fetches a backup', async ({ page, context, browserName }) => {
  await login(page);
  if (browserName === 'chromium') await context.grantPermissions(['clipboard-read', 'clipboard-write']);
  await page.goto('/settings/backup');
  await row(page, /Into my Google Drive/).tap();
  await full(page, 'nightly');
  await page.getByLabel('Your password').fill(PASSWORD);
  await page.getByRole('button', { name: 'Make my script' }).tap();
  await expect(page.getByText('Your script is ready')).toBeVisible();
  await noSidewaysScroll(page);
  await full(page, 'nightly-ready');
  // Safari's engine never lets a test read the clipboard, so there the test only listens.
  if (browserName !== 'chromium') await page.evaluate(() => { let copied = ''; Object.assign(navigator.clipboard, { writeText: async (t: string) => { copied = t; }, readText: async () => copied }); });
  await page.getByRole('button', { name: 'Copy the script' }).tap();
  await expect(page.getByText('Script copied')).toBeVisible();
  const script = await page.evaluate(() => navigator.clipboard.readText());
  const key = /const KEY = '([^']+)'/.exec(script)![1]!;
  expect(script).toContain("const ADDRESS = 'http://localhost:5174'");

  // What the script does, without the login.
  const ask = (path: string, init?: RequestInit) => fetch(API_ROOT + path, { ...init, headers: { authorization: `Bearer ${key}`, 'content-type': 'application/json' } });
  const got = await ask('/api/nightly-backup');
  expect([got.status, got.headers.get('content-disposition')]).toEqual([200, expect.stringContaining('money-2027-01-10.moneybackup')]);
  const bytes = (await got.arrayBuffer()).byteLength;
  expect((await ask('/api/nightly-backup/done', { method: 'POST', body: JSON.stringify({ bytes }) })).status).toBe(200);
  expect((await ask('/api/home')).status).toBe(401);
  await expect(page.getByText('Last copy: Today')).toBeVisible({ timeout: 8000 }); // the page sees it by itself
  await page.goto('/settings/backup');
  await expect(row(page, /Into my Google Drive/)).toContainText('On. The last one: Today');
  await row(page, /Into my Google Drive/).tap();
  await page.getByRole('button', { name: 'Turn it off' }).tap();
  await expect(page.getByText('The nightly copy is off')).toBeVisible();
  expect((await ask('/api/nightly-backup')).status).toBe(401);
});

test('a new password works at once, and the old one does not', async ({ page }) => {
  const change = async (now: string, next: string) => {
    await page.goto('/settings/safety');
    await page.getByRole('button', { name: 'Change my password' }).tap();
    await page.getByLabel('Password now').fill(now);
    await page.getByLabel('New password').fill(next);
    await page.getByRole('button', { name: 'Change it' }).tap();
  };
  await login(page);
  await change(PASSWORD, 'short');
  await expect(page.getByRole('alert')).toHaveText('The new password needs 10 characters or more.');
  await full(page, 'password');
  await change(PASSWORD, 'three new words');
  await expect(page.getByText('Password changed')).toBeVisible();
  try {
    await page.goto('/settings');
    await page.getByRole('button', { name: 'Log out' }).tap();
    await page.getByLabel('Username').fill('ravi');
    await page.getByLabel('Password').fill(PASSWORD);
    await page.getByRole('button', { name: 'Log in' }).tap();
    await expect(page.getByRole('alert')).toHaveText('The username or password is wrong. Try again.');
    await page.getByLabel('Password').fill('three new words');
    await page.getByRole('button', { name: 'Log in' }).tap();
    await expect(page.getByRole('heading', { name: 'Settings' })).toBeVisible();
  } finally {
    await (await sender(page))('POST', '/auth/password', { now: 'three new words', next: PASSWORD });
  }
});

test('a screen that breaks shows a way out, and the rest works', async ({ page, errors }) => {
  await login(page);
  const said = page.waitForRequest('**/api/problems');
  await page.route('**/api/budgets*', (r) => r.fulfill({ json: { nothing: 'that it knows' } }));
  await page.goto('/budgets');
  await expect(page.getByText('This screen broke')).toBeVisible();
  expect((await said).postDataJSON()).toMatchObject({ kind: 'TypeError', page: '/budgets' });
  await full(page, 'broken');
  await page.getByRole('link', { name: 'Go to Home' }).tap();
  await expect(page.getByText('Hi, Ravi')).toBeVisible();
  errors.length = 0;
});

test('the move to another database is a list of steps', async ({ page }) => {
  await login(page);
  await setClock(page, '2027-01-10T04:30:00Z');
  await page.goto('/settings/backup/move');
  await expect(page.getByRole('listitem')).toHaveCount(7);
  await noSidewaysScroll(page);
  await full(page, 'move');
});
