import { expect, test as base, type Page } from '@playwright/test';

/** STACK is set when the finished containers are tested instead of the development server. */
export const STACK = process.env.STACK;
export const API_ROOT = STACK ?? 'http://localhost:8082';
const API = `${API_ROOT}/api/test`;
export const PASSWORD = 'test-password-1';

/** Safari's words for a request to our own server that stopped because the test opened another page. */
const cancelled = (text: string) => /localhost:\d+\/api\/\S+ due to access control checks\.$/.test(text);

/** Every test starts empty at 10:00 on 10 January 2027 in India, and fails on any browser error. */
export const test = base.extend<{ errors: string[] }>({
  errors: [async ({ page, request }, use) => {
    await request.post(`${API}/clock`, { data: { now: '2027-01-10T04:30:00Z' } });
    await request.post(`${API}/reset`);
    await page.clock.install({ time: new Date('2027-01-10T04:30:00Z') });
    const errors: string[] = [];
    page.on('pageerror', (e) => { if (!cancelled(e.message)) errors.push(e.message); });
    page.on('console', (m) => { if (m.type() === 'error' && !m.text().includes('401') && !cancelled(m.text())) errors.push(m.text()); });
    await use(errors);
    expect(errors).toEqual([]);
  }, { auto: true }],
});

export async function setClock(page: Page, iso: string) {
  await page.request.post(`${API}/clock`, { data: { now: iso } });
}

export async function login(page: Page) {
  await page.goto('/');
  await page.getByLabel('Username').fill('ravi');
  await page.getByLabel('Password').fill(PASSWORD);
  await page.getByRole('button', { name: 'Log in' }).tap();
  await expect(page.getByText('Hi, Ravi')).toBeVisible();
}

/** Asks the server as this login, for what a test needs but does not check on the screen. */
export async function sender(page: Page) {
  const token = decodeURIComponent((await page.context().cookies()).find((c) => c.name === 'XSRF-TOKEN')!.value);
  return async (method: string, path: string, data?: unknown) => {
    const res = await page.request.fetch(`/api${path}`, { method, data, headers: { 'x-xsrf-token': token } });
    expect(res.ok(), `${path}: ${await res.text()}`).toBe(true);
    const text = await res.text();
    return text ? JSON.parse(text) : null;
  };
}

export async function setLimit(page: Page, rupees: string) {
  await page.goto('/settings/limit');
  await page.getByLabel('What you can spend in a day').fill(rupees);
  await page.getByRole('button', { name: 'Save limit' }).tap();
  await expect(page.getByText('Daily limit saved')).toBeVisible();
  await page.goto('/');
}

export async function type(page: Page, digits: string) {
  for (const d of digits) await page.getByRole('button', { name: d, exact: true }).tap();
}

export async function addExpense(page: Page, amount: string, category = 'Food', account = 'Cash') {
  await page.getByRole('link', { name: 'Add a transaction' }).tap();
  await type(page, amount);
  await page.getByRole('group', { name: 'Category' }).getByRole('button', { name: category }).tap();
  await page.getByRole('group', { name: 'Account' }).getByRole('button', { name: account }).tap();
  await page.getByRole('button', { name: 'Save expense' }).tap();
  await expect(page.getByText('Expense saved')).toBeVisible();
}

/** The page does not move sideways, and no text runs out of the screen or out of its card. */
export const noSidewaysScroll = async (page: Page) => {
  expect(await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)).toBeLessThanOrEqual(0);
  expect(await page.evaluate(() => {
    const out: string[] = [], words = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT), range = document.createRange();
    for (let node = words.nextNode(); node; node = words.nextNode()) {
      const from = node.parentElement!;
      if (!node.textContent!.trim() || from.closest('script, style, noscript')) continue;
      let limit = window.innerWidth, free = false; // free: he can slide it, or it is cut with dots on purpose
      for (let e: Element | null = from; e && e !== document.body; e = e.parentElement) {
        if (getComputedStyle(e).overflowX !== 'visible') { free = true; break; }
        if (e.matches('.card, .glass')) limit = Math.min(limit, e.getBoundingClientRect().right);
      }
      range.selectNodeContents(node);
      if (!free && range.getBoundingClientRect().width > 1 && range.getBoundingClientRect().right > limit + 1) out.push(node.textContent!.trim());
    }
    return out;
  })).toEqual([]);
};

export const shot = (page: Page, phase: number, name: string) =>
  page.screenshot({ path: `e2e/screenshots/phase-${phase}/${name}-${test.info().project.name}.png`, scale: 'css' });
