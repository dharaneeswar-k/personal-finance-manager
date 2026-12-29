import { expect, type Page } from '@playwright/test';
import { login, noSidewaysScroll, setClock, test } from './helpers';

const full = (page: Page, name: string) => page.screenshot({ path: `e2e/screenshots/phase-19/${name}-${test.info().project.name}.png`, fullPage: true, scale: 'css' });
const card = (page: Page) => page.locator('.card');
const DAY = 86_400_000, today = Date.parse('2027-01-10T00:00:00Z');
const back = (d: number) => new Date(today - d * DAY);
const iso = (d: Date) => d.toISOString().slice(0, 10);

/** Made-up numbers for ten weeks: food every day and more on Saturdays, a shop he likes, a subscription that got dearer, three salaries, rent and a loan. */
async function aLife(page: Page, balance: number) {
  const token = decodeURIComponent((await page.context().cookies()).find((c) => c.name === 'XSRF-TOKEN')!.value);
  const send = async (method: string, path: string, data?: unknown) => {
    const res = await page.request.fetch(`/api${path}`, { method, data, headers: { 'x-xsrf-token': token } });
    expect(res.ok(), `${path}: ${await res.text()}`).toBe(true);
    const text = await res.text();
    return text ? JSON.parse(text) : null;
  };
  const accounts: { id: number; name: string; balancePaise: number }[] = await send('GET', '/accounts'), categories: { id: number; name: string }[] = await send('GET', '/categories');
  const icici = accounts.find((a) => a.name === 'ICICI')!.id, category = (name: string) => categories.find((c) => c.name === name)!.id;
  const entry = (rupees: number, name: string, merchant: string, date: string, type = 'EXPENSE') => send('POST', '/transactions', { type, amountPaise: rupees * 100, accountId: icici, categoryId: category(name), merchant, date });
  const work: (() => Promise<unknown>)[] = [];
  for (let d = 1; d <= 70; d++) {
    const day = back(d), saturday = day.getUTCDay() === 6;
    work.push(() => entry(saturday ? 380 : 90 + ((d * 7) % 5) * 15, 'Food', saturday ? 'Swiggy' : 'Tea stall', iso(day)));
    if (d % 3 === 0) work.push(() => entry(30 + ((d * 11) % 4) * 20, 'Travel', 'Metro', iso(day)));
    if (d % 9 === 0) work.push(() => entry(d % 18 === 0 ? 250 : 990, 'Shopping', 'Market', iso(day)));
  }
  for (const m of ['2026-11-01', '2026-12-01', '2027-01-01']) work.push(() => entry(32000, 'Salary', 'Office', m, 'INCOME'));
  work.push(() => entry(149, 'Fun', 'Netflix', '2026-11-08'), () => entry(149, 'Fun', 'Netflix', '2026-12-08'), () => entry(199, 'Fun', 'Netflix', '2027-01-08'));
  while (work.length) await Promise.all(work.splice(0, 6).map((w) => w()));
  const bill = (name: string, rupees: number, of: string, nextDue: string) => send('POST', '/bills', { name, amountPaise: rupees * 100, categoryId: category(of), accountId: icici, repeats: 'MONTHLY', nextDue, remindDays: 3 });
  await bill('Salary', 32000, 'Salary', '2027-02-01');
  await bill('Room rent', 8000, 'Bills', '2027-01-20');
  await send('POST', '/goals', { name: 'Goa trip', targetPaise: 2000000, targetDate: '2027-09-10', emergency: false });
  const set = async (rupees: number) => {
    const now = (await send('GET', '/accounts') as { id: number; balancePaise: number; openingBalancePaise: number }[]).find((a) => a.id === icici)!;
    await send('PATCH', `/accounts/${icici}`, { openingBalancePaise: now.openingBalancePaise + rupees * 100 - now.balancePaise });
  };
  await set(balance);
  return { send, set, icici, category };
}

test('an empty app: the coach says what it needs, and still answers', async ({ page }) => {
  await login(page);
  await page.getByRole('link', { name: 'Coach' }).tap();
  await expect(page.getByRole('heading', { name: 'Money coach' })).toBeVisible();
  await expect(page.getByText('When does your salary come?')).toBeVisible();
  await full(page, 'empty');
  await noSidewaysScroll(page);
  for (const path of ['ahead', 'tips', 'health', 'week', 'learned', 'why', 'save', 'what-if', 'challenge', 'goals']) {
    await page.goto(`/coach/${path}`);
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
    await expect(page.getByText('Loading…')).toHaveCount(0);
    await expect(page.getByText('This did not load')).toHaveCount(0);
    await noSidewaysScroll(page);
  }
});

test('rent that is not safe comes first, and one tap sets a limit that makes it safe', async ({ page }) => {
  await login(page);
  await aLife(page, 9500);
  await page.goto('/coach');
  await expect(card(page)).toContainText('Enough for Room rent');
  await expect(page.getByText('Room rent is not safe yet')).toBeVisible();
  await expect(page.getByText('In your accounts', { exact: true })).toBeVisible();
  await full(page, 'not-safe');
  await noSidewaysScroll(page);
  await page.getByRole('button', { name: 'Use ₹68 a day' }).tap();
  await expect(page.getByText('Daily limit saved')).toBeVisible();
  await expect(page.getByText('Room rent is not safe yet')).toHaveCount(0);
  await page.goto('/settings/limit');
  await expect(page.getByLabel('What you can spend in a day')).toHaveValue('68');
});

test('the coach with ten weeks of entries', async ({ page }) => {
  await login(page);
  const { send } = await aLife(page, 20000);
  await page.goto('/coach');
  await expect(card(page)).toContainText('Left on 31 January');
  await expect(card(page)).toContainText('Enough for Room rent');
  await full(page, 'coach');
  await noSidewaysScroll(page);
  await page.getByRole('link', { name: /more$/ }).tap();
  await expect(page.getByText('Netflix costs more now')).toBeVisible();

  // A tip he does not want goes away, and comes back with Undo.
  await page.getByRole('button', { name: /Netflix costs more now/ }).tap();
  await page.getByRole('button', { name: 'Not now' }).tap();
  await expect(page.getByText('Hidden for 2 weeks')).toBeVisible();
  await expect(page.getByText('Netflix costs more now')).toHaveCount(0);
  await page.getByRole('button', { name: 'Undo' }).tap();
  await expect(page.getByText('Netflix costs more now')).toBeVisible();

  await full(page, 'tips');
  await noSidewaysScroll(page);

  // Questions
  await page.goto('/coach');
  const box = page.getByLabel('Your question');
  await box.fill('how much did i spend at swiggy last week');
  await page.getByRole('button', { name: 'Ask', exact: true }).tap();
  await expect(page.getByRole('heading', { name: '₹380 at Swiggy last week' })).toBeVisible();
  await box.fill('can i buy a phone for 15k');
  await box.press('Enter');
  await expect(page.getByRole('heading', { name: 'Not before 1 Feb' })).toBeVisible();
  await full(page, 'ask');
  await noSidewaysScroll(page);
  await box.fill('panam sollu da');
  await box.press('Enter');
  await expect(page.getByRole('heading', { name: 'I am not sure what you mean' })).toBeVisible();
  await noSidewaysScroll(page);

  // Every place that the coach can send him to is a real page.
  const all = new Set<string>();
  for (const path of ['', '/tips', '/health', '/learned']) for (const m of JSON.stringify(await send('GET', `/coach${path}`)).matchAll(/"to":"([^"]+)"/g)) all.add(m[1]!);
  for (const question of ['how much did i spend', 'will my money last', 'next bill', 'net worth', 'my balance', 'how much did i save', 'when do i reach my goal', 'how much came in', 'which loan first', 'can i take an emi of 2000', 'my habits', 'my subscriptions', 'my investments',
    'gold worth', 'inflation', 'which stock to buy', 'card bill', 'who owes me', 'how was my week', 'give me a challenge']) for (const l of (await send('POST', '/coach/ask', { text: question })).links) all.add(l.to);
  expect(all.size).toBeGreaterThan(20);
  for (const to of all) {
    await page.goto(to);
    await expect(page.getByRole('heading', { level: 1 }), to).toBeVisible();
    await expect(page.getByText('This page does not exist'), to).toHaveCount(0);
  }
});

test('each day until the salary, and the pages behind the coach', async ({ page }) => {
  await login(page);
  await aLife(page, 20000);
  await page.goto('/coach');
  await card(page).tap();
  await expect(page.getByText(/^About ₹/)).toBeVisible();
  const line = page.getByRole('slider', { name: 'What you have on each day' });
  await line.press('Home');
  for (let i = 0; i < 10; i++) await line.press('ArrowRight');
  await expect(page.getByText('Wednesday, 20 January')).toBeVisible();
  await expect(page.getByText('Room rent −₹8,000')).toBeVisible();
  await expect(page.getByText(/^\d+ of \d+ times your real spending was inside my range/)).toBeVisible();
  await full(page, 'ahead');
  await noSidewaysScroll(page);

  await page.goto('/coach/health');
  await page.getByRole('button', { name: /Money for bad days/ }).tap();
  await expect(page.getByText('It lasts')).toBeVisible();
  await full(page, 'health');
  await noSidewaysScroll(page);

  await page.goto('/coach/learned');
  await expect(page.getByText('You spend the most on Saturdays')).toBeVisible();
  await page.getByRole('button', { name: /You spend the most on Saturdays/ }).tap();
  await full(page, 'learned');
  await noSidewaysScroll(page);
  await page.getByRole('link', { name: 'Add it as a bill' }).first().tap();
  await expect(page.getByLabel('Name')).toHaveValue('Netflix');
  await expect(page.getByLabel('Amount')).toHaveValue('199');

  await page.goto('/coach/why');
  await page.getByRole('button', { name: /Food/ }).tap();
  await full(page, 'why');
  await noSidewaysScroll(page);

  await page.goto('/coach/save');
  await expect(card(page)).toContainText('You can keep in a month');
  await full(page, 'save');
  await noSidewaysScroll(page);

  await page.goto('/coach/week?ago=1');
  await page.getByRole('button', { name: 'Saturday, 2 January' }).tap();
  await expect(page.getByText('Saturday, 2 January: ')).toBeVisible();
  await full(page, 'week');
  await noSidewaysScroll(page);
  await page.goto('/coach/goals');
  await expect(page.getByText('Goa trip')).toBeVisible();
  await full(page, 'goals');
  await noSidewaysScroll(page);
});

test('what if the salary stops, with higher prices and a new EMI', async ({ page }) => {
  await login(page);
  await aLife(page, 20000);
  await page.goto('/coach/what-if?salary=0');
  await expect(page.getByText('With no salary')).toBeVisible();
  await expect(card(page)).toContainText('Your money is gone on');
  await full(page, 'what-if-no-salary');
  await noSidewaysScroll(page);
  await page.getByRole('button', { name: 'It stops' }).tap();
  await expect(card(page)).toContainText('In your accounts in one year');
  await page.getByRole('button', { name: 'New EMI' }).tap();
  await page.getByLabel('EMI a month').fill('3000');
  await page.getByRole('button', { name: 'Prices', exact: true }).tap();
  await expect(page.getByText('In 2024 prices in India rose 5.0% (World Bank).')).toBeVisible();
  await page.getByRole('button', { name: '5% higher' }).tap();
  await expect(page.getByText('With prices up 5%, a new EMI')).toBeVisible();
  await expect(card(page)).toContainText('If nothing changes');
  await full(page, 'what-if');
  await noSidewaysScroll(page);
});

test('one week challenge', async ({ page }) => {
  await login(page);
  await aLife(page, 20000);
  await page.goto('/coach/challenge');
  await expect(page.getByRole('button', { name: 'Start: One week without Tea stall' })).toBeVisible();
  await full(page, 'challenge-choose');
  await page.getByRole('button', { name: 'Start: One week without Tea stall' }).tap();
  await expect(page.getByText('Your week has started')).toBeVisible();
  await expect(card(page)).toContainText('One week without Tea stall');
  await expect(card(page)).toContainText('7 days left');
  await full(page, 'challenge');
  await noSidewaysScroll(page);
  await setClock(page, '2027-01-17T04:30:00Z');
  await page.clock.setFixedTime(new Date('2027-01-17T04:30:00Z'));
  await page.goto('/notifications');
  await expect(page.getByText('Challenge won')).toBeVisible();
});

test('narrow phones: every page of the coach fits', async ({ page }) => {
  await login(page);
  await aLife(page, 9500);
  const size = page.viewportSize()!;
  for (const width of [340, 360]) {
    await page.setViewportSize({ width, height: size.height });
    for (const path of ['', '/ahead', '/tips', '/health', '/week?ago=1', '/learned', '/why', '/save', '/what-if', '/challenge', '/goals']) {
      await page.goto(`/coach${path}`);
      await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
      await expect(page.getByText('Loading…')).toHaveCount(0);
      await noSidewaysScroll(page);
      // Everything he can tap is at least 44 px high.
      expect(await page.evaluate(() => [...document.querySelectorAll('main button, main a, .screen button, .screen a')].filter((b) => {
        const r = b.getBoundingClientRect();
        return r.height > 0 && r.height < 43.5;
      }).map((b) => `${b.textContent} ${b.getBoundingClientRect().height}`))).toEqual([]);
    }
  }
  await page.goto('/coach');
  await expect(page.getByText('Room rent is not safe yet')).toBeVisible();
  await full(page, 'narrow');
});

test('what a fund did before', async ({ page }) => {
  // The old prices come from AMFI, which the tests do not ask. This answer is made up; how it is counted is in CoachTest.
  await page.route('**/api/investments/*/past', (route) => route.fulfill({ json: {
    months: 120, from: '2017-01-31', all: true, growth: [{ years: 1, perYear: -21 }, { years: 3, perYear: 118 }, { years: 5, perYear: 132 }, { years: 10, perYear: 124 }],
    rolling: { worst: -186, middle: 124, best: 413, howMany: 108, below: 21 }, sipPaise: 150000, sip: { low: 9400000, middle: 12200000, high: 15800000 },
  } }));
  await login(page);
  const token = decodeURIComponent((await page.context().cookies()).find((c) => c.name === 'XSRF-TOKEN')!.value);
  const post = async (path: string, data: unknown) => {
    const res = await page.request.post(`/api${path}`, { data, headers: { 'x-xsrf-token': token } });
    expect(res.ok(), await res.text()).toBe(true);
    return res.json();
  };
  const accounts: { id: number; name: string }[] = await (await page.request.get('/api/accounts')).json();
  await post('/investments', { type: 'FUND', name: 'Sample Index Fund', sip: { amountPaise: 150000, day: 12, accountId: accounts.find((a) => a.name === 'slice')!.id, nextDue: '2027-01-12' } });
  await page.goto('/investments');
  await page.locator('#holdings a', { hasText: 'Sample Index Fund' }).tap();
  await expect(page.getByRole('heading', { name: 'What it did before' })).toBeVisible();
  await expect(page.getByText('−2.1%')).toBeVisible();
  await page.getByRole('button', { name: 'Good and bad years' }).tap();
  await expect(page.getByText('21 of 108')).toBeVisible();
  await expect(page.getByText('It can go differently from now on')).toBeVisible();
  await full(page, 'fund');
  await noSidewaysScroll(page);
});
