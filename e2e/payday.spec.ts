import { expect, type Page } from '@playwright/test';
import { login, noSidewaysScroll, setClock, test } from './helpers';

const full = (page: Page, name: string) => page.screenshot({ path: `e2e/screenshots/phase-18/${name}-${test.info().project.name}.png`, fullPage: true, scale: 'css' });
const card = (page: Page) => page.locator('.card');

/** A new day for the server and for the phone. */
async function day(page: Page, iso: string) {
  await setClock(page, iso);
  await page.clock.setFixedTime(new Date(iso));
}

/** Made-up numbers: ₹32,000 on the 11th, rent, a recharge, a SIP, an emergency fund and an insurance. */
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
  await send('PATCH', `/accounts/${icici}`, { openingBalancePaise: 420000 });
  const bill = (name: string, rupees: number, of: string, nextDue: string) => send('POST', '/bills', { name, amountPaise: rupees * 100, categoryId: category(of), accountId: icici, repeats: 'MONTHLY', nextDue, remindDays: 3 });
  await bill('Salary', 32000, 'Salary', '2027-01-11');
  await bill('Room rent', 8000, 'Bills', '2027-01-15');
  await bill('Recharge', 299, 'Bills', '2027-01-28');
  await send('POST', '/investments', { type: 'FUND', name: 'Index fund', sip: { amountPaise: 200000, day: 20, accountId: icici, nextDue: '2027-01-20' } });
  await send('POST', '/goals', { name: 'Emergency fund', targetPaise: 6000000, targetDate: '2028-09-10', emergency: true });
  await send('POST', '/year', { name: 'Bike insurance', amountPaise: 600000, dueOn: '2027-05-05' });
  const spend = (rupees: number) => send('POST', '/transactions', { type: 'EXPENSE', amountPaise: rupees * 100, accountId: icici, categoryId: category('Food') });
  return { send, bill, spend, icici, category };
}

test('the salary comes, he splits it, and each day has its amount', async ({ page }) => {
  await login(page);
  const { send, spend, icici, category } = await aLife(page);
  await page.getByRole('link', { name: 'Pay day' }).tap();
  await expect(card(page)).toContainText('Your salary comes tomorrow');
  await expect(page.getByText('Must pay', { exact: true })).toBeVisible();
  await full(page, 'waiting');
  await noSidewaysScroll(page);

  await day(page, '2027-01-11T04:30:00Z');
  await send('POST', '/transactions', { type: 'INCOME', amountPaise: 3200000, accountId: icici, categoryId: category('Salary') });
  await page.goto('/');
  await full(page, 'home-split');
  await page.getByRole('link', { name: /Your salary came\. Split it\?/ }).tap();
  await expect(card(page)).toContainText('₹32,000');
  // 32000 - 8000 - 299 - 2000 (SIP) - 3000 (60000 in 20 months) - 1500 (6000 in 4 months) = 17201, for 31 days
  await expect(page.getByText('₹554 a day for 31 days')).toBeVisible();
  await full(page, 'came');
  await noSidewaysScroll(page);
  await page.getByRole('button', { name: 'Start this month' }).tap();
  await expect(page.getByText('Your month has started')).toBeVisible();
  await expect(card(page)).toContainText('₹554');
  await page.getByRole('button', { name: 'Undo' }).tap();
  await expect(page.getByRole('button', { name: 'Start this month' })).toBeVisible();
  await page.getByRole('button', { name: 'Start this month' }).tap();
  await expect(card(page)).toContainText('31 days to go');

  await page.getByRole('checkbox', { name: /Emergency fund/ }).tap();
  await expect(page.getByText('Emergency fund is done')).toBeVisible();
  await full(page, 'running');
  await noSidewaysScroll(page);
  await page.goto('/plan/goals');
  await expect(card(page)).toContainText('₹3,000');

  await spend(1500);
  await day(page, '2027-01-12T04:30:00Z');
  await page.goto('/payday');
  await expect(page.getByText('You spent more than planned')).toBeVisible();
  await page.getByRole('button', { name: 'How I get this' }).tap();
  await expect(page.getByText('Left for today and after')).toBeVisible();
  await full(page, 'over');
  await page.getByRole('button', { name: 'Use ₹523 a day' }).tap();
  await expect(card(page)).toContainText('₹523');
  await page.getByRole('switch', { name: /Keep unused money/ }).tap();
  await expect(page.getByRole('switch', { name: /Keep unused money/ })).toHaveAttribute('aria-checked', 'true');
  await day(page, '2027-01-13T04:30:00Z');
  await page.goto('/payday');
  await expect(card(page), 'nothing was spent on the 12th: 15701 / 29').toContainText('₹541');
  await day(page, '2027-02-08T04:30:00Z');
  await page.goto('/payday');
  await expect(page.getByText('The last 3 days')).toBeVisible();
  await full(page, 'last-days');
});

test('he changes his split and it always fits', async ({ page }) => {
  await login(page);
  await aLife(page);
  await page.goto('/payday');
  await page.getByRole('link', { name: 'Change the split' }).tap();
  const part = (name: string) => page.locator('.thing', { hasText: name });
  await part('Emergency fund').getByRole('button', { name: '% of salary' }).tap();
  await part('Emergency fund').getByLabel('Percent').fill('15');
  await expect(part('Emergency fund')).toContainText('₹4,800');
  await expect(part('Emergency fund')).toContainText('Reached in 13 months');
  await page.getByRole('button', { name: 'Add a part' }).tap();
  await page.getByLabel('Name').fill('New phone');
  await page.getByLabel('Each pay day').last().fill('1200');
  await full(page, 'split');
  await noSidewaysScroll(page);
  await page.getByRole('button', { name: 'Save my split' }).tap();
  await expect(page.getByText('Split saved')).toBeVisible();
  await expect(page.getByText('New phone')).toBeVisible();
  await expect(page.getByText('₹458 a day for 31 days')).toBeVisible();

  await page.getByRole('link', { name: 'Change the split' }).tap();
  await part('Bike insurance').getByRole('button', { name: '₹', exact: true }).tap();
  await part('Bike insurance').getByLabel('Each pay day').fill('20000');
  await expect(card(page), 'never more than it needs').toContainText('₹312');
  await page.getByLabel('Each pay day').last().fill('30000');
  await expect(card(page)).toContainText('Too much by');
  await expect(page.getByRole('button', { name: 'Save my split' })).toBeDisabled();
});

test('without a salary he starts with the money he has, and sees how it went', async ({ page }) => {
  await login(page);
  const { send, spend } = await aLife(page);
  const bills: { id: number; name: string }[] = await send('GET', '/bills');
  for (const b of bills) await send('DELETE', `/bills/${b.id}`);
  await send('DELETE', `/investments/${(await send('GET', '/investments')).holdings[0].id}/sip`);
  await page.goto('/payday');
  await expect(page.getByText('Tell me your salary first')).toBeVisible();
  await full(page, 'no-salary');
  await page.getByRole('link', { name: /Use the money I have now/ }).tap();
  await expect(page.getByLabel('Money I can use')).toHaveValue('4200');
  await expect(page.getByText('Too much', { exact: true })).toBeVisible();
  await page.getByLabel('Money I can use').fill('9000');
  await expect(page.getByText('₹145 a day for 31 days')).toBeVisible();
  await full(page, 'start-now');
  await noSidewaysScroll(page);
  await page.getByRole('button', { name: 'Start this month' }).tap();
  await expect(card(page)).toContainText('₹145');
  await spend(100);
  await day(page, '2027-02-12T04:30:00Z');
  await page.goto('/payday');
  await page.getByRole('link', { name: /How my months went/ }).tap();
  await expect(page.getByRole('heading', { name: '10 January to 9 February' })).toBeVisible();
  await expect(page.getByText('was planned to put aside, but not ticked')).toBeVisible();
  await full(page, 'past');
  await noSidewaysScroll(page);
});
