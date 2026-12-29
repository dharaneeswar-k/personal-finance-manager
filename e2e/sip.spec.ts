import { expect, type Page } from '@playwright/test';
import { login, noSidewaysScroll, setClock, test } from './helpers';

const full = (page: Page, name: string) => page.screenshot({ path: `e2e/screenshots/phase-15/${name}-${test.info().project.name}.png`, fullPage: true, scale: 'css' });
const section = (page: Page, name: string) => page.locator('section', { has: page.getByRole('heading', { name, exact: true }) });
const banks = (page: Page) => page.getByRole('group', { name: 'Which bank?' });

async function send(page: Page, method: string, path: string, data?: unknown) {
  const token = decodeURIComponent((await page.context().cookies()).find((c) => c.name === 'XSRF-TOKEN')!.value);
  const res = await page.request.fetch(`/api${path}`, { method, data, headers: { 'x-xsrf-token': token } });
  expect(res.ok(), `${path}: ${await res.text()}`).toBe(true);
  const text = await res.text();
  return text ? JSON.parse(text) : null;
}
const account = async (page: Page, name: string): Promise<number> => (await send(page, 'GET', '/accounts')).find((a: { name: string }) => a.name === name).id;

async function addFd(page: Page) {
  await page.getByLabel('Amount', { exact: true }).fill('50000');
  await page.getByLabel('Interest a year').fill('7');
  await page.getByRole('button', { name: 'Save FD' }).tap();
}

test('a deposit in a bank he adds by hand, and Undo takes both away', async ({ page }) => {
  await login(page);
  await page.goto('/investments/add-fd');
  await page.getByRole('button', { name: 'Add another bank' }).tap();
  await addFd(page);
  await expect(page.getByRole('alert')).toHaveText('Type the name of the bank.');
  await page.getByLabel('Name of the bank').fill('union  BANK');
  await page.getByRole('button', { name: 'Save FD' }).tap();
  await expect(page.getByRole('alert')).toHaveText('Union is already in the list. Choose it above.');
  await page.getByRole('group', { name: 'Known banks' }).getByRole('button', { name: 'Indian Bank' }).tap();
  await expect(page.getByLabel('Name of the bank')).toHaveValue('Indian Bank');
  await page.getByLabel('Money in that account now').fill('12500');
  await noSidewaysScroll(page);
  await full(page, 'fd-new-bank');
  await page.getByRole('button', { name: 'Save FD' }).tap();
  await expect(page.getByText('FD saved')).toBeVisible();
  await expect(section(page, 'Fixed deposits')).toContainText('Indian Bank FD');
  expect((await send(page, 'GET', '/accounts')).find((a: { name: string }) => a.name === 'Indian Bank').balancePaise).toBe(1250000);

  await page.getByRole('button', { name: 'Undo' }).tap();
  await expect(page.getByText('Indian Bank FD')).toHaveCount(0);
  await page.goto('/investments/add-fd');
  await expect(banks(page).getByRole('button')).toHaveText(['ICICI', 'slice', 'Union', 'Add another bank']);

  // Adding it again brings the same bank back, and its next deposit is one tap
  await page.getByRole('button', { name: 'Add another bank' }).tap();
  await page.getByLabel('Name of the bank').fill('indian bank');
  await page.getByLabel('Money in that account now').fill('800');
  await addFd(page);
  await expect(page.getByText('FD saved')).toBeVisible();
  expect((await send(page, 'GET', '/accounts')).find((a: { name: string }) => a.name === 'Indian Bank').balancePaise).toBe(80000);
  await page.goto('/investments/add-fd');
  await expect(banks(page).getByRole('button')).toHaveText(['ICICI', 'slice', 'Union', 'Indian Bank', 'Add another bank']);
  await noSidewaysScroll(page);
});

test('a new SIP: add it, see it everywhere, and confirm it on the day', async ({ page }) => {
  await login(page);
  await send(page, 'PATCH', `/accounts/${await account(page, 'ICICI')}`, { openingBalancePaise: 1000000 });
  await page.goto('/investments/sips');
  await expect(page.getByText('No SIP yet')).toBeVisible();
  await full(page, 'sips-empty');
  await page.getByRole('link', { name: 'Add a SIP' }).tap();
  await page.getByRole('button', { name: 'Save SIP' }).tap();
  await expect(page.getByRole('alert')).toHaveText('Search for your fund, or type its name.');
  await page.getByLabel('Fund').fill('Sample Index Fund');
  await page.getByLabel('Each month').fill('2500');
  await expect(page.getByText('The next one is on 5 February 2027.')).toBeVisible();
  await page.getByLabel('Day of the month').selectOption('12th');
  await expect(page.getByText('The next one is on 12 January 2027.')).toBeVisible();
  await expect(page.locator('.card .big')).toHaveText('₹30,000');
  await noSidewaysScroll(page);
  await full(page, 'add-sip');
  await page.getByRole('button', { name: 'Save SIP' }).tap();
  await expect(page.getByText('SIP saved')).toBeVisible();

  await expect(page.locator('.card')).toContainText('Next in 2 days, 12 Jan');
  await expect(page.locator('.card .big')).toHaveText('₹2,500');
  await page.goto('/plan');
  await expect(section(page, 'Pay next').getByRole('link')).toHaveText(/Sample Index FundSIP, 12 Jan, in 2 days₹2,500/);
  await expect(section(page, 'What you pay')).toContainText('₹2,500 a month, in 2 days');
  await page.goto('/worth');
  await expect(section(page, 'Saving for')).toContainText('₹2,500 a month');
  await page.goto('/plan/afford');
  await expect(section(page, 'How I get this')).toContainText('Monthly SIPsbefore then−₹2,500');
  await expect(page.locator('.card .big')).toHaveText('₹7,500');

  await setClock(page, '2027-01-12T04:30:00Z');
  await page.clock.setSystemTime(new Date('2027-01-12T04:30:00Z'));
  await page.goto('/investments/sips');
  await expect(page.getByRole('heading', { name: 'Did your SIP of ₹2,500 go through?' })).toBeVisible();
  await page.getByRole('button', { name: 'Yes, add it' }).tap();
  await expect(page.getByRole('alert')).toHaveText('Type the units from your statement.');
  await page.getByLabel(/Units you got/).fill('12.5');
  await page.getByRole('button', { name: 'Yes, add it' }).tap();
  await expect(page.getByText('SIP added')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Yes, add it' })).toHaveCount(0);
  await expect(page.locator('.card')).toContainText('Next in 31 days, 12 Feb');
  await expect(section(page, 'Your SIPs')).toContainText('Worth ₹2,500');
  const icici = (await send(page, 'GET', '/accounts')).find((a: { name: string }) => a.name === 'ICICI');
  expect(icici.balancePaise).toBe(750000);
});

test('a SIP that is already running, a bank with too little money, and hidden amounts', async ({ page }) => {
  await login(page);
  await send(page, 'PATCH', `/accounts/${await account(page, 'slice')}`, { openingBalancePaise: 100000 });
  await page.goto('/investments/add/sip');
  await page.getByLabel('Fund').fill('Sample Flexi Cap Fund - Direct Plan - Growth');
  await page.getByLabel('Each month').fill('5000');
  await page.getByRole('switch', { name: /It is already running/ }).tap();
  await page.getByRole('button', { name: 'Save SIP' }).tap();
  await expect(page.getByRole('alert')).toContainText('Type the units you have.');
  await page.getByLabel('Units till now').fill('412.55');
  await page.getByLabel('You put in').fill('60000');
  await page.getByLabel('First SIP on').fill('2026-01-05');
  await noSidewaysScroll(page);
  await full(page, 'add-sip-running');
  await page.getByRole('button', { name: 'Save SIP' }).tap();
  await expect(page.getByText('SIP saved')).toBeVisible();
  const first = (await send(page, 'GET', '/investments/sips')).items[0];
  await send(page, 'PUT', `/investments/${first.id}/price`, { price: 163.21 });
  await send(page, 'POST', '/investments', { type: 'FUND', name: 'Sample Index Fund', sip: { amountPaise: 150000, day: 12, accountId: await account(page, 'slice'), nextDue: '2027-01-12' } });
  await page.goto('/investments/sips');
  await expect(page.locator('.card .big')).toHaveText('₹6,500');
  await expect(page.locator('.card')).toContainText('Put in ₹60,000');
  await expect(page.locator('.card')).toContainText('Profit +₹7,332'); // 412.55 x 163.21 = 67,332.29
  const cards = section(page, 'Your SIPs').getByRole('link');
  await expect(cards.nth(0)).toContainText('slice has ₹1,000. ₹1,500 is needed by 12 January.');
  await expect(cards.nth(1)).toContainText('On the 5th, from ICICI');
  await noSidewaysScroll(page);
  await full(page, 'sips');
  await page.goto('/investments');
  await expect(section(page, 'Every month')).toContainText('Next in 2 days');
  await noSidewaysScroll(page);
  await full(page, 'investments');

  await page.goto('/');
  await page.getByRole('button', { name: 'Hide amounts' }).tap();
  for (const path of ['/investments/sips', '/investments/sip-calculator', '/plan']) {
    await page.goto(path);
    await expect(page.locator('.screen .title').first()).toBeVisible();
    // Hidden amounts are blurred by their class, so an amount outside it would stay readable
    expect(await page.evaluate(() => { const out: string[] = [], w = document.createTreeWalker(document.querySelector('.screen')!, NodeFilter.SHOW_TEXT); while (w.nextNode()) if (/₹\s*\d/.test(w.currentNode.textContent!) && !w.currentNode.parentElement!.closest('.amt')) out.push(w.currentNode.textContent!); return out; })).toEqual([]);
  }
});

test('the calculator: monthly, one time and a goal, with the sum shown', async ({ page }) => {
  await login(page);
  await page.goto('/investments');
  await page.getByRole('link', { name: /SIP calculator/ }).tap();
  const big = page.locator('.card .big');
  await expect(big).toHaveText('₹11,61,695'); // ₹5,000 for 10 years at 12%, as the fund houses show it
  await expect(page.locator('.card')).toContainText('₹6,00,000');
  await expect(page.locator('.card')).toContainText('+₹5,61,695');
  await expect(page.getByText('₹6,48,685')).toBeVisible(); // 11,61,695 / 1.06^10
  await expect(section(page, 'What if').locator('.list > div')).toHaveText([/₹500 more each month.*\+₹1,16,170/, /Raise it 10% every year.*\+₹5,25,503/, /Keep it 5 more years/, /Start one year later.*−₹1,87,588/, /It grows only 8%.*−₹2,40,867/]);
  await full(page, 'calculator');

  const years = section(page, 'Year by year');
  await years.getByRole('button', { name: 'Every year' }).tap();
  await expect(years.locator('tbody tr')).toHaveCount(10);
  await expect(years.locator('tbody tr').first()).toHaveText('1₹60,000₹64,047');
  const head = (await years.locator('thead').boundingBox())!, body = (await years.locator('tbody').boundingBox())!;
  expect(head.y + head.height).toBeLessThanOrEqual(body.y + 1); // the names are above the numbers
  await page.getByLabel('Raise it each year').fill('10');
  await expect(big).toHaveText('₹16,87,199');
  await expect(years.locator('tbody tr').nth(1)).toContainText('₹5,500');
  await noSidewaysScroll(page);
  await full(page, 'calculator-years');
  await years.getByRole('button', { name: 'How I get this' }).tap();
  await expect(years.locator('.list')).toContainText('₹5,050 + ₹5,000, then 1% more₹10,150.50');
  await years.getByRole('slider').press('Home');
  await years.getByRole('slider').press('ArrowRight');
  await expect(years.locator('.worth')).toHaveText('About ₹64,047');
  await expect(years.locator('.bar-key')).toContainText('You put in ₹60,000');

  await page.getByRole('button', { name: 'One time' }).tap();
  await expect(big).toHaveText('₹3,10,585');
  await expect(page.getByLabel('Raise it each year')).toHaveCount(0);
  await page.getByRole('button', { name: 'For a goal' }).tap();
  await page.getByLabel('Raise it each year').fill('0');
  await expect(big).toHaveText('₹4,305'); // the smallest that reaches ₹10,00,000
  await page.getByRole('switch', { name: /This is today's price/ }).tap();
  await expect(page.locator('.card')).toContainText('For ₹17,90,848 in 10 years');
  await full(page, 'calculator-goal');

  await page.getByLabel('For how long').fill('0');
  await expect(page.getByRole('alert')).toHaveText('Type 1 to 40 years.');
  await expect(page.locator('.card')).toHaveCount(0);
  await page.getByLabel('For how long').fill('10');
  await page.getByRole('switch', { name: /This is today's price/ }).tap();
  await page.getByRole('link', { name: 'Add this SIP' }).tap();
  await expect(page.getByLabel('Each month')).toHaveValue('4,305');
});

test('the largest numbers stay inside a small phone', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 740 });
  await login(page);
  await page.goto('/investments/sip-calculator');
  await page.getByRole('button', { name: 'Every year' }).tap();
  for (const [monthly, years, rate, raise] of [['9999', '30', '15', '10'], ['200000', '10', '12', '0'], ['1000000', '40', '30', '50']]) {
    await page.getByLabel('Each month').fill(monthly!);
    await page.getByLabel('For how long').fill(years!);
    await page.getByLabel('Return a year').fill(rate!);
    await page.getByLabel('Raise it each year').fill(raise!);
    await expect(page.locator('tbody tr')).toHaveCount(Number(years));
    await noSidewaysScroll(page);
    await full(page, `calculator-${monthly}`);
  }
  await page.goto('/investments/add/sip?amount=99999999');
  await expect(page.locator('.card .big')).toHaveText('₹1,19,99,99,988');
  await noSidewaysScroll(page);
});
