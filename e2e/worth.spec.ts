import { expect, type Page } from '@playwright/test';
import { login, noSidewaysScroll, setClock, setLimit, test } from './helpers';

const full = (page: Page, name: string) => page.screenshot({ path: `e2e/screenshots/phase-14/${name}-${test.info().project.name}.png`, fullPage: true, scale: 'css' });
const section = (page: Page, name: string) => page.locator('section', { has: page.getByRole('heading', { name, exact: true }) });
/** ₹1,06,606.07 as paise, with its sign. */
const paise = (text: string) => Math.round(Number(text.replace(/[₹,+]/g, '').replace('−', '-')) * 100);

/** Ten weeks of made-up money: a salary, a rent, small things each day, one phone, a deposit and a share. */
async function aLife(page: Page) {
  const token = decodeURIComponent((await page.context().cookies()).find((c) => c.name === 'XSRF-TOKEN')!.value);
  const send = async (method: string, path: string, data?: unknown) => {
    const res = await page.request.fetch(`/api${path}`, { method, data, headers: { 'x-xsrf-token': token } });
    expect(res.ok(), `${path}: ${await res.text()}`).toBe(true);
    const text = await res.text();
    return text ? JSON.parse(text) : null;
  };
  const accounts: { id: number; name: string }[] = await send('GET', '/accounts'), categories: { id: number; name: string }[] = await send('GET', '/categories');
  const icici = accounts.find((a) => a.name === 'ICICI')!.id, category = (name: string) => categories.find((c) => c.name === name)!.id;
  const add = (type: string, rupees: number, name: string, merchant: string, date: string) => send('POST', '/transactions', { type, amountPaise: rupees * 100, categoryId: category(name), accountId: icici, merchant, date });
  const bill = (name: string, rupees: number, of: string, nextDue: string) => send('POST', '/bills', { name, amountPaise: rupees * 100, categoryId: category(of), accountId: icici, repeats: 'MONTHLY', nextDue, remindDays: 3 });
  await setClock(page, '2026-10-31T04:30:00Z');
  await send('PATCH', `/accounts/${icici}`, { openingBalancePaise: 6000000 });
  await setClock(page, '2027-01-10T04:30:00Z');
  for (const month of ['2026-11', '2026-12', '2027-01']) {
    await add('INCOME', 32000, 'Salary', 'Salary', `${month}-01`);
    await add('EXPENSE', 9500, 'Bills', 'Room rent', `${month}-03`);
  }
  for (let d = 1; d <= 70; d += 2) await add('EXPENSE', 500, 'Food', 'Small things', new Date(Date.UTC(2026, 10, d)).toISOString().slice(0, 10));
  await add('EXPENSE', 24000, 'Shopping', 'Phone shop', '2026-12-05');
  await bill('Room rent', 9500, 'Bills', '2027-02-03');
  await bill('Salary', 32000, 'Salary', '2027-02-01');
  await send('POST', '/investments/fd', { accountId: icici, amountPaise: 2500000, rate: 7, months: 12, startDate: '2026-12-15' });
  const share = await send('POST', '/investments', { type: 'STOCK', name: 'Company A', code: 'COMPA', buy: { quantity: 10, costPaise: 600000, date: '2027-01-04', accountId: icici } });
  await send('PUT', `/investments/${share.id}/price`, { price: 650 });
}

test('a new user is told the two steps to see one year ahead', async ({ page }) => {
  await login(page);
  await page.goto('/worth');
  const year = section(page, 'In one year');
  await expect(year.getByRole('link')).toHaveText([/Add your salary/, /Set your daily limit/]);
  await expect(page.locator('.worth-line')).toHaveCount(0);
  await full(page, 'first');
  await year.getByRole('link', { name: /Add your salary/ }).tap();
  await page.getByLabel('Amount').fill('32000');
  await page.getByLabel('Next pay day').fill('2027-02-01');
  await page.getByRole('button', { name: 'Save this income' }).tap();
  await expect(page.getByText('Salary saved')).toBeVisible();
  await expect(year.getByRole('link')).toHaveText([/Set your daily limit/]);
  await setLimit(page, '400');
  await page.goto('/worth');
  await expect(year.locator('.worth')).toHaveText('About ₹2,38,000');
  await expect(year).toContainText('on 10 January 2028');
  await year.getByRole('button', { name: 'How I get this' }).tap();
  await expect(year.locator('.list')).toContainText('₹400 a day, your limit');
});

test('the page shows the change, both sides, the past and one year ahead', async ({ page }) => {
  await login(page);
  await aLife(page);
  await page.goto('/worth');
  const card = page.locator('.card'), past = section(page, 'Till now'), year = section(page, 'In one year');
  await expect(card).toContainText('more this month');
  await expect(card).toContainText('Investments');
  await expect(year.locator('.worth')).toContainText('About');
  await full(page, 'life');

  // The line answers a finger and the keyboard.
  const line = past.getByRole('slider'), box = (await line.boundingBox())!;
  await expect(past).toContainText('Slide to see each week');
  await expect(past.locator('p').first()).toHaveText('Today');
  await page.touchscreen.tap(box.x + 2, box.y + box.height / 2);
  await expect(past.locator('p').first()).toHaveText('1 November 2026');
  await line.press('End');
  await expect(past.locator('p').first()).toHaveText('Today');
  await line.press('ArrowLeft');
  await expect(past.locator('p').first()).toHaveText('3 January 2027');
  await expect(line).toHaveAttribute('aria-valuetext', /^3 Jan 2027, ₹/);

  // Every part of the sum is there, and it adds up to the paisa.
  const goal = await year.locator('.worth').textContent();
  await year.getByRole('button', { name: 'How I get this' }).tap();
  const amounts = (await year.locator('.list .list-amount').allTextContents()).map(paise);
  expect(amounts.slice(0, -1).reduce((a, b) => a + b, 0)).toBe(amounts.at(-1));
  expect(Math.round(amounts.at(-1)! / 100)).toBe(paise(goal!.replace('About ', '')) / 100);
  await expect(year.locator('.list')).toContainText('last 10 weeks');
  await expect(year).toContainText('Big one-time buys are not counted again: Phone shop ₹24,000');
  await full(page, 'sum');
  for (const width of [360, 390]) {
    await page.setViewportSize({ width, height: 844 });
    await noSidewaysScroll(page);
    const cut = await page.locator('.halves .amt, .list-amount, .card .amt, .line-ends').evaluateAll((all) => all.filter((e) => e.scrollWidth > e.clientWidth + 1 && getComputedStyle(e).display !== 'inline').map((e) => e.textContent));
    expect(cut, `cut off at ${width}`).toEqual([]);
  }

  await page.getByRole('button', { name: /You owe/ }).tap();
  await expect(page.locator('#owe')).toBeInViewport();
  await expect(page.locator('#owe')).toContainText('Nothing.');
});

test('hidden amounts stay hidden on the graph too', async ({ page }) => {
  await login(page);
  await aLife(page);
  await page.goto('/');
  await page.getByRole('button', { name: /hide/i }).tap();
  await page.goto('/worth');
  await expect(page.getByRole('slider')).toHaveCount(2);
  for (const line of await page.getByRole('slider').all()) await expect(line).not.toHaveAttribute('aria-valuetext', /₹/);
  await full(page, 'hidden');
});
