import { expect } from '@playwright/test';
import fs from 'node:fs';
import path from 'node:path';
import pixelmatch from 'pixelmatch';
import { PNG } from 'pngjs';
import { API_ROOT, login, setClock, STACK, test } from './helpers';

/**
 * The strongest check of the design: the sample numbers are typed into the real app, over four days, through the real API.
 * The real, logged-in Home must then look like the approved picture. The name is swapped, because the test user is made up.
 * Newer than the picture, on his wish: the settings button, which is taken out here, and the menu, which is covered in both. menu.spec.ts checks these two.
 */
test('the real Home is the approved picture', async ({ page, browser }, info) => {
  test.skip(info.project.name !== 'chromium', 'The picture was made in Chromium');
  test.setTimeout(60_000);
  const day = async (d: number, time = '04:30') => setClock(page, `2026-12-${d}T${time}:00Z`);
  await day(24);
  await login(page);
  const token = decodeURIComponent((await page.context().cookies()).find((c) => c.name === 'XSRF-TOKEN')!.value);
  const send = async <T = unknown>(method: string, url: string, data?: object) => {
    const res = await page.request.fetch(`/api${url}`, { method, data, headers: { 'x-xsrf-token': token } });
    expect(res.status(), `${method} ${url}`).toBeLessThan(300);
    const text = await res.text();
    return (text ? JSON.parse(text) : null) as T;
  };
  type Named = { id: number; name: string; balancePaise: number };
  const accounts = await send<Named[]>('GET', '/accounts');
  const categories = await send<Named[]>('GET', '/categories');
  const id = (list: Named[], name: string) => list.find((i) => i.name === name)!.id;
  const add = (type: string, amount: number, category: string, account: string, note: string, date?: string) =>
    send('POST', '/transactions', { type, amountPaise: amount * 100, categoryId: id(categories, category), accountId: id(accounts, account), note, date });

  // The picture is of an app that is set up. Until then Home has one more row, which settings.spec.ts checks.
  for (const step of ['SALARY', 'BILLS']) await send('POST', `/setup/${step}/skip`);
  await send('PUT', '/daily-limit', { amountPaise: 60000 });
  await add('INCOME', 31960, 'Salary', 'ICICI', 'Salary', '2026-12-01');
  const before = { Food: 4385, Travel: 1715, Shopping: 3400, Bills: 2650, Fun: 1050, Health: 600, Gym: 1000, Family: 2000 };
  for (const [name, amount] of Object.entries(before)) await add('EXPENSE', amount, name, 'ICICI', name, '2026-12-02');
  const limits = { Food: 6000, Travel: 2500, Shopping: 4000, Bills: 3000, Fun: 1500, Health: 1000, Gym: 1500, Family: 3200 };
  for (const [name, amount] of Object.entries(limits)) await send('PUT', `/budgets/${id(categories, name)}`, { amountPaise: amount * 100 });
  await add('EXPENSE', 300, 'Food', 'ICICI', 'Lunch');
  await day(25);
  await add('EXPENSE', 250, 'Food', 'ICICI', 'Dinner');
  await day(26);
  await add('INCOME', 40, 'Cashback', 'slice', 'Cashback');
  await day(26, '05:30');
  await add('EXPENSE', 250, 'Food', 'slice', 'Swiggy');
  await day(27);
  await add('EXPENSE', 185, 'Travel', 'ICICI', 'Metro card');
  await day(27, '05:30');
  await add('EXPENSE', 15, 'Food', 'Cash', 'Tea');
  const balances = { ICICI: 21900, slice: 12400, 'Union Bank': 8250, Cash: 650 };
  for (const a of await send<Named[]>('GET', '/accounts')) {
    const wanted = balances[a.name as keyof typeof balances];
    if (wanted !== undefined) await send('PATCH', `/accounts/${a.id}`, { openingBalancePaise: wanted * 100 - a.balancePaise });
  }
  const { token: key } = await send<{ token: string }>('POST', '/sms/token');
  for (const ref of ['123456789012', '123456789013']) {
    await page.request.post(API_ROOT + '/api/ingest/sms', { headers: { authorization: key.startsWith('Bearer') ? key : `Bearer ${key}` }, data: { text: `ICICI Bank Acct XX123 debited for Rs 75.00 on 27-Dec-26; RAVI KUMAR credited. UPI:${ref}` } });
  }

  const options = { viewport: { width: 390, height: 1922 }, deviceScaleFactor: 2, reducedMotion: 'reduce' as const, timezoneId: 'Asia/Kolkata' };
  const design = await browser.newPage(options);
  await design.goto(`file://${path.resolve('ui-reference/home.html')}`);
  await design.evaluate(() => document.fonts.ready);
  const real = await (await browser.newContext({ ...options, storageState: await page.context().storageState() })).newPage();
  await real.goto(`${STACK ?? 'http://localhost:5174'}/`);
  await expect(real.getByText('Hi, Ravi')).toBeVisible();
  await real.locator('.head .title').evaluate((e) => { e.textContent = 'Hi, Dharaneeswar'; });
  await real.getByRole('link', { name: 'Settings', exact: true }).evaluate((e) => e.remove());
  await real.evaluate(() => document.fonts.ready);
  // His new menu is a little wider. The covered one in the picture gets the same box, so both covers hide the same place and nothing else.
  const wider = await real.getByRole('navigation', { name: 'Main' }).evaluate((e) => getComputedStyle(e).marginLeft);
  await design.getByRole('navigation', { name: 'Main' }).evaluate((e, m) => { Object.assign((e as HTMLElement).style, { marginLeft: m, marginRight: m }); }, wider);
  const folder = 'e2e/screenshots/phase-6';
  const a = PNG.sync.read(await design.screenshot({ fullPage: true, mask: [design.getByRole('navigation', { name: 'Main' })] }));
  const shot = await real.screenshot({ fullPage: true, mask: [real.getByRole('navigation', { name: 'Main' })] });
  fs.writeFileSync(`${folder}/real-home-like-the-picture.png`, shot);
  const b = PNG.sync.read(shot);
  expect([b.width, b.height]).toEqual([a.width, a.height]);
  const diff = new PNG({ width: a.width, height: a.height });
  const wrong = pixelmatch(a.data, b.data, diff.data, a.width, a.height, { threshold: 0.01, includeAA: true });
  await info.attach('diff', { body: PNG.sync.write(diff), contentType: 'image/png' });
  console.log(`Real Home against the picture: ${((wrong / (a.width * a.height)) * 100).toFixed(3)}% differs`);
  expect(wrong / (a.width * a.height)).toBeLessThanOrEqual(0.001);
  await design.close();
  await real.context().close();
});
