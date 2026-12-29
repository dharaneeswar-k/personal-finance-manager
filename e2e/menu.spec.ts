import { expect, type Page } from '@playwright/test';
import { login, noSidewaysScroll, sender, setClock, setLimit, test } from './helpers';

const full = (page: Page, name: string) => page.screenshot({ path: `e2e/screenshots/phase-13/${name}-${test.info().project.name}.png`, fullPage: true, scale: 'css' });
const menu = (page: Page) => page.getByRole('navigation', { name: 'Main' });

async function addBill(page: Page, name: string, amount: string, date: string) {
  await page.goto('/plan/bills/new');
  await page.getByLabel('Name').fill(name);
  await page.getByLabel('Amount').fill(amount);
  await page.getByLabel('Next date').fill(date);
  await page.getByRole('group', { name: 'Category' }).getByRole('button', { name: 'Bills' }).tap();
  await page.getByRole('button', { name: 'Save bill' }).tap();
  await expect(page.getByText('Bill saved')).toBeVisible();
}

test('the menu opens every part of the app, and settings has its own button', async ({ page }) => {
  await login(page);
  await expect(menu(page).getByRole('link')).toHaveText(['Home', 'Spends', 'Pay day', '', 'Plan', 'Worth', 'Coach']);
  for (const [tab, title] of [['Spends', 'Spends'], ['Pay day', 'Pay day'], ['Plan', 'Plan'], ['Worth', 'Net worth'], ['Coach', 'Money coach']] as const) {
    await menu(page).getByRole('link', { name: tab }).tap();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText(title);
    await expect(menu(page).locator('[aria-current]')).toHaveText(tab);
    await expect(page.getByText({ Spends: 'Nothing here yet', 'Pay day': 'Tell me your salary first', Plan: 'Nothing to pay in the next 30 days', Worth: 'Goals', Coach: 'Can I afford this?' }[tab], { exact: true })).toBeVisible();
    await full(page, `first-${tab.toLowerCase().replace(' ', '-')}`);
    await noSidewaysScroll(page);
  }
  await menu(page).getByRole('link', { name: 'Spends' }).tap();
  const parts = page.getByRole('navigation', { name: 'Spends' });
  await parts.getByRole('link', { name: 'Budgets' }).tap();
  await expect(page.locator('.tile')).toHaveCount(8);
  await parts.getByRole('link', { name: 'Reports' }).tap();
  await expect(page.getByRole('button', { name: 'Week' })).toBeVisible();
  await expect(menu(page).locator('[aria-current]')).toHaveText('Spends');
  await page.goto('/dues');
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Plan');

  await page.goto('/payday');
  for (const width of [360, 375, 390]) {
    await page.setViewportSize({ width, height: 844 });
    for (const place of await menu(page).getByRole('link').all()) {
      const size = await place.evaluate((e) => { const box = e.getBoundingClientRect(), words = document.createRange(); words.selectNodeContents(e); return { box: box.width, words: words.getBoundingClientRect().width }; });
      expect(size.box, `wide enough for a finger at ${width}`).toBeGreaterThanOrEqual(44);
      expect(size.words, `the name fits at ${width}`).toBeLessThanOrEqual(size.box);
    }
  }
  await page.goto('/');
  for (const width of [360, 390]) {
    await page.setViewportSize({ width, height: 844 });
    const name = page.locator('.head .title');
    await name.evaluate((e) => { e.textContent = 'Hi, Dharaneeswar'; });
    expect(await name.evaluate((e) => e.scrollWidth - e.clientWidth), `the name fits at ${width}`).toBeLessThanOrEqual(0);
    await noSidewaysScroll(page);
  }
  await page.getByRole('link', { name: 'Settings', exact: true }).tap();
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Settings');
});

test('the salary is told once, then Home asks on pay day', async ({ page }) => {
  await login(page);
  await full(page, 'home-first');
  // Two or more open money steps are one question. When only the salary is open, Home asks for that.
  await expect(page.getByRole('link', { name: /Set up your app/ })).toBeVisible();
  const send = await sender(page);
  for (const step of ['BALANCES', 'BILLS', 'LIMIT']) await send('POST', `/setup/${step}/skip`);
  await page.goto('/');
  await page.getByRole('link', { name: /When does your salary come/ }).tap();
  await expect(page.getByLabel('Name')).toHaveValue('Salary');
  await page.getByLabel('Amount').fill('32000');
  await page.getByLabel('Next pay day').fill('2027-02-01');
  await full(page, 'salary');
  await page.getByRole('button', { name: 'Save this income' }).tap();
  await expect(page.getByText('Salary saved')).toBeVisible();
  await expect(page.getByText('Hi, Ravi')).toBeVisible();
  await expect(page.getByText('When does your salary come')).toHaveCount(0);
  await setClock(page, '2027-02-01T04:30:00Z');
  await page.clock.setFixedTime(new Date('2027-02-01T04:30:00Z'));
  await page.goto('/');
  await page.getByRole('link', { name: /Did Salary come/ }).tap();
  await page.getByRole('button', { name: 'It arrived' }).tap();
  await expect(page.getByText('Salary added')).toBeVisible();
  await page.goto('/');
  await expect(page.locator('.card-three')).toContainText('₹32,000');
  await expect(page.getByText('Did Salary come')).toHaveCount(0);
});

test('a card bill and a bill are paid from Home with two taps', async ({ page }) => {
  await login(page);
  await setLimit(page, '400');
  await addBill(page, 'Recharge', '299', '2027-01-18');
  await addBill(page, 'Room rent', '8000', '2027-01-09');
  await page.goto('/plan/cards/new');
  for (const [label, value] of [['Name', 'FD card'], ['Limit', '20000'], ['Bill comes on day', '2'], ['Pay by day', '13'], ['You owe on it now', '3500'], ['Of that, still open on the last bill', '2000']] as const) await page.getByLabel(label).fill(value);
  await page.getByRole('button', { name: 'Save card' }).tap();
  await expect(page.getByText('Card added')).toBeVisible();
  await page.goto('/');
  const next = page.locator('section', { hasText: 'Pay next' }).getByRole('link');
  await expect(next).toHaveText([/Room rent1 day late₹8,000/, /FD cardDue in 3 days₹2,000/, /RechargeDue in 8 days₹299/]);
  await full(page, 'home-pay-next');
  await noSidewaysScroll(page);
  await menu(page).getByRole('link', { name: 'Plan' }).tap();
  await expect(page.locator('.card')).toContainText('short');
  await full(page, 'dues');
  await noSidewaysScroll(page);
  await menu(page).getByRole('link', { name: 'Home' }).tap();

  await next.filter({ hasText: 'FD card' }).tap();
  const paid = page.getByRole('button', { name: 'I paid it' });
  await expect(paid).toBeInViewport({ ratio: 1 });
  await page.screenshot({ path: `e2e/screenshots/phase-13/pay-card-${test.info().project.name}.png`, scale: 'css' });
  await paid.tap();
  await expect(page.getByText('Payment saved')).toBeVisible();
  await menuHome(page);
  await expect(next).toHaveText([/Room rent1 day late/, /Recharge/, /Room rentDue in 30 days/]);
  await next.filter({ hasText: 'Recharge' }).tap();
  await expect(page.locator('.fold', { hasText: 'Recharge' }).getByRole('button', { name: 'I paid it' })).toBeInViewport({ ratio: 1 });
  await page.locator('.fold', { hasText: 'Recharge' }).getByRole('button', { name: 'I paid it' }).tap();
  await expect(page.getByText('Recharge marked as paid')).toBeVisible();
  await menuHome(page);
  await expect(next).toHaveText([/Room rent/, /Room rent/]);
  await page.goto('/worth');
  await expect(page.getByRole('link', { name: /FD card/ })).toContainText('₹1,500');
  await full(page, 'worth');
});

const menuHome = async (page: Page) => {
  await page.getByRole('button', { name: 'Back' }).tap();
  await expect(page.getByText('Hi, Ravi')).toBeVisible();
};
