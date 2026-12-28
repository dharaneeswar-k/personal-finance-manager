import { expect, type Page } from '@playwright/test';
import { API_ROOT, login, noSidewaysScroll, setClock, test } from './helpers';

const full = (page: Page, name: string) => page.screenshot({ path: `e2e/screenshots/phase-16/${name}-${test.info().project.name}.png`, fullPage: true, scale: 'css' });
const section = (page: Page, name: string) => page.locator('section', { has: page.getByRole('heading', { name, exact: true }) });

/** Made-up gold fund prices on each weekday from 1 December to 8 January, that go up and down a little. */
async function goldFunds(page: Page) {
  const days: Record<string, number> = {};
  let nav = 100;
  for (let t = Date.UTC(2026, 11, 1), i = 0; t <= Date.UTC(2027, 0, 8); t += 86400_000) {
    const day = new Date(t);
    if (day.getUTCDay() % 6 === 0) continue;
    nav *= 1 + [0.6, -0.3, 0.9, -0.7, 0.4][i++ % 5]! / 100;
    days[day.toISOString().slice(0, 10)] = Number(nav.toFixed(4));
  }
  days['2027-01-07'] = 101; // the last two are easy to check by hand
  days['2027-01-08'] = 102.01;
  await page.request.post(`${API_ROOT}/api/test/gold`, { data: days });
}

async function addGold(page: Page, grams: string, paid: string, more: { bought?: string; now?: string }) {
  await page.goto('/investments/add/gold');
  await page.getByRole('button', { name: '22 carat' }).tap();
  await page.getByLabel('Grams').fill(grams);
  await page.getByLabel('You paid in all, with charges').fill(paid);
  if (more.bought) await page.getByLabel('Bought on').fill(more.bought);
  if (more.now) await page.getByLabel('Shop price today, 1 gram of 22 carat').fill(more.now);
}

test('his gold goes up and down with the gold funds, and a big move is told', async ({ page }) => {
  await login(page);
  await goldFunds(page);
  await addGold(page, '10', '130000', { now: '0' });
  await page.getByRole('button', { name: 'Save' }).tap();
  await expect(page.getByRole('alert')).toHaveText('Type a price above ₹0.');
  await page.getByLabel('Shop price today, 1 gram of 22 carat').fill('12120');
  await noSidewaysScroll(page);
  await full(page, 'add-gold');
  await page.getByRole('button', { name: 'Save' }).tap();

  const row = section(page, 'Gold price').getByRole('link');
  await expect(row).toContainText('1 gram, 22 carat');
  await expect(row).toContainText('Up ₹120 since 7 January'); // 12120 / 1.01 = 12000
  await expect(row).toContainText('₹12,120');
  await noSidewaysScroll(page);
  await full(page, 'investments');
  await row.tap();
  const gold = section(page, 'Gold price');
  await expect(gold.locator('.list > div')).toHaveCount(3);
  await expect(gold.locator('.list > div').first()).toContainText('Since 7 January');
  await expect(gold.locator('.list > div').first()).toContainText('Up 1%, ₹120 a gram');
  await expect(gold.locator('.list > div').first()).toContainText('+₹1,200');
  await expect(gold).toContainText('You typed ₹12,120 for 1 gram. The first change comes after the next market day.');
  await expect(gold.locator('.line-ends')).toContainText('8 Jan');
  await expect(gold.locator('.line-ends')).toContainText('Slide to see each day');
  await gold.getByRole('slider').press('ArrowLeft');
  await expect(gold.locator('.worth')).toHaveText('₹12,000');
  await noSidewaysScroll(page);

  // Monday night: the funds went down 3%
  await page.request.post(`${API_ROOT}/api/test/gold`, { data: { '2027-01-11': 98.9497 } });
  await setClock(page, '2027-01-11T17:30:00Z');
  await page.clock.setFixedTime(new Date('2027-01-11T17:30:00Z'));
  await page.reload();
  await expect(page.locator('.card .big')).toHaveText('₹1,17,564');
  await expect(page.getByText('₹11,756.40')).toBeVisible();
  await expect(gold).toContainText('You typed ₹12,120 yesterday. Since then gold funds went down 3% (the middle of 3 funds). So 1 gram is ₹11,756.');
  await expect(gold.locator('.list > div').first()).toContainText('−₹3,636');
  await noSidewaysScroll(page);
  await full(page, 'gold');
  await page.goto('/notifications');
  await expect(page.getByText('Gold went down 3% in a day')).toBeVisible();
  await expect(page.getByText('1 gram is about ₹11,756 now. Your gold is worth ₹3,636 less.')).toBeVisible();
});

test("old gold asks for today's price once", async ({ page }) => {
  await login(page);
  await goldFunds(page);
  await addGold(page, '8', '40000', { bought: '2023-05-04' });
  await page.getByRole('button', { name: 'Save' }).tap();
  const row = section(page, 'Gold price').getByRole('link');
  await expect(row).toContainText("Type today's price once");
  await row.tap();
  await expect(page.getByText("Type today's shop price once")).toBeVisible();
  await noSidewaysScroll(page);
  await full(page, 'old-gold');
  await page.getByLabel('Price for one gram today').fill('12120');
  await page.getByRole('button', { name: 'Save' }).tap();
  await expect(page.locator('.card .big')).toHaveText('₹96,960');
  await expect(section(page, 'Gold price').locator('.list > div')).toHaveCount(3);
});
