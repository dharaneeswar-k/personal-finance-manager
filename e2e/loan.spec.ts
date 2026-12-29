import { expect, type Page } from '@playwright/test';
import { login, noSidewaysScroll, setClock, test } from './helpers';

/** Also looks at a narrow phone, where long amounts get cut first. */
const full = async (page: Page, name: string) => {
  const size = page.viewportSize()!;
  await noSidewaysScroll(page);
  await page.setViewportSize({ width: 340, height: size.height });
  await noSidewaysScroll(page);
  await page.setViewportSize(size);
  await page.waitForTimeout(150); // the glass is drawn again after the size change
  await page.screenshot({ path: `e2e/screenshots/phase-17/${name}-${test.info().project.name}.png`, fullPage: true, scale: 'css' });
};
const section = (page: Page, name: string) => page.locator('section', { has: page.getByRole('heading', { name, exact: true }) });

/** Made-up money: a salary, a rent, a daily limit, and ₹1,00,000 in the bank. */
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
  await setClock(page, '2026-10-31T04:30:00Z');
  await send('PATCH', `/accounts/${icici}`, { openingBalancePaise: 10000000 });
  await setClock(page, '2027-01-10T04:30:00Z');
  const bill = (name: string, rupees: number, of: string, nextDue: string) => send('POST', '/bills', { name, amountPaise: rupees * 100, categoryId: category(of), accountId: icici, repeats: 'MONTHLY', nextDue, remindDays: 3 });
  await bill('Room rent', 8000, 'Bills', '2027-02-03');
  await bill('Salary', 32000, 'Salary', '2027-02-01');
  await send('PUT', '/daily-limit', { amountPaise: 20000 });
  const loan = (more: object): Promise<{ id: number }> => send('POST', '/loans', { kind: 'PRODUCT', floating: false, paidBefore: 0, accountId: icici, feePaise: 0, closeCharge: null, remindDays: 3, ...more });
  return { send, icici, category, bill, loan };
}

test('he adds a running loan from the empty page, and a bill for it goes away', async ({ page }) => {
  await login(page);
  const { bill } = await aLife(page);
  await bill('Laptop EMI', 5387, 'Bills', '2027-01-12');
  await page.goto('/dues');
  await page.getByRole('link', { name: /Loans and EMIs/ }).tap();
  await expect(page.getByText('No loans yet')).toBeVisible();
  await full(page, 'empty');
  await page.locator('a.wide', { hasText: 'Add a loan' }).tap();
  await page.getByRole('button', { name: 'Save loan' }).tap();
  await expect(page.getByRole('alert')).toHaveText('Give the loan a name.');
  await page.getByLabel('Name').fill('Laptop');
  await page.getByLabel('You borrowed').fill('60000');
  await page.getByLabel('For', { exact: true }).fill('12');
  await page.getByLabel('EMI each month').fill('5387');
  await page.getByLabel('First EMI').fill('2026-09-12');
  await expect(page.getByLabel('EMIs you paid already')).toHaveValue('4');
  await expect(page.locator('.card')).toContainText('Really 14% a year');
  await expect(page.locator('.card')).toContainText('12 Aug 2027');
  await expect(page.getByRole('switch', { name: /Remove the bill "Laptop EMI"/ })).toHaveAttribute('aria-checked', 'true');
  await full(page, 'add');
  await page.getByRole('button', { name: 'Save loan' }).tap();
  await expect(page.getByText('Laptop added')).toBeVisible();
  await expect(page.locator('.card')).toContainText('₹40,921');
  await expect(page.locator('.card')).toContainText('4 of 12 EMIs paid');
  await page.goto('/plan/bills');
  await expect(page.getByText('Room rent')).toBeVisible();
  await expect(page.getByText('Laptop EMI')).toHaveCount(0);
});

test('one tap pays the EMI, and it can be taken back', async ({ page }) => {
  await login(page);
  const { loan } = await aLife(page);
  const { id } = await loan({ name: 'Laptop', amountPaise: 6000000, rate: 14, months: 12, emiPaise: 538700, firstDue: '2026-09-12', paidBefore: 4 });
  await page.goto('/');
  await page.getByRole('link', { name: /Laptop EMI, in 2 days/ }).tap();
  const next = section(page, 'Next EMI');
  await expect(next).toContainText('EMI 5 of 12');
  await expect(next).toContainText('12 January, in 2 days');
  await full(page, 'loan');
  await next.getByRole('button', { name: 'I paid it' }).tap();
  await expect(page.getByText('EMI 5 is paid')).toBeVisible();
  await expect(next).toContainText('EMI 6 of 12');
  await page.getByRole('button', { name: 'Undo' }).tap();
  await expect(next).toContainText('EMI 5 of 12');
  await next.getByRole('button', { name: 'Other amount' }).tap();
  await next.getByLabel('How much did you pay?').fill('5500');
  await next.getByRole('button', { name: 'I paid this' }).tap();
  await expect(section(page, 'What you did')).toContainText('₹5,500');
  await section(page, 'What you did').getByRole('button', { name: 'Take back' }).tap();
  await expect(next).toContainText('EMI 5 of 12');
  await expect(section(page, 'What you did')).toHaveCount(0);

  await page.getByRole('link', { name: /All EMIs/ }).tap();
  await expect(page.getByRole('button', { name: /2026 to 2027/ })).toHaveAttribute('aria-expanded', 'true');
  await expect(page.locator('.numbers tbody tr')).toHaveCount(7);
  await full(page, 'table');
  const file = page.waitForEvent('download');
  await page.getByRole('link', { name: 'Save as an Excel sheet' }).tap();
  expect((await file).suggestedFilename()).toBe('emi-table.xlsx');
  await page.goto(`/plan/loans/${id}`);
  await page.getByRole('button', { name: 'Remove this loan' }).tap();
  await expect(page.getByText('Loan removed')).toBeVisible();
  await page.getByRole('button', { name: 'Undo' }).tap();
  await expect(page.getByRole('link', { name: /Laptop/ })).toBeVisible();
});

test('paying early shows the saving first, then saves it', async ({ page }) => {
  await login(page);
  const { loan } = await aLife(page);
  const { id } = await loan({ name: 'Bike loan', kind: 'VEHICLE', amountPaise: 9000000, rate: 11.5, months: 36, emiPaise: 296800, firstDue: '2026-07-05', paidBefore: 7 });
  await page.goto(`/plan/loans/${id}`);
  await page.getByRole('link', { name: /Pay some of it early/ }).tap();
  await page.getByLabel('How much?').fill('20000');
  const card = page.locator('.card');
  await expect(card).toContainText('You save in interest');
  await expect(page.getByRole('button', { name: 'I paid ₹20,000 early' })).toBeEnabled();
  await expect(card).toContainText('Earlier by');
  const saved = (await card.locator('.big').textContent())!;
  await full(page, 'early');
  await page.getByRole('button', { name: 'Smaller EMI' }).tap();
  await expect(card).toContainText('New EMI');
  await page.getByRole('button', { name: 'Finish earlier' }).tap();
  await expect(card.locator('.big')).toHaveText(saved);
  await page.getByRole('button', { name: 'I paid ₹20,000 early' }).tap();
  await expect(page.getByText('Paid early, saved')).toBeVisible();
  await expect(section(page, 'What you did')).toContainText(`saves ${saved}`);

  await page.getByRole('link', { name: /Pay some of it early/ }).tap();
  await page.getByRole('button', { name: 'Every month' }).tap();
  await page.getByLabel('How much more each month?').fill('500');
  await page.getByRole('button', { name: 'My EMI is now ₹3,468' }).tap();
  await expect(section(page, 'Next EMI')).toContainText('₹3,468');

  await page.getByRole('link', { name: /The bank changed something/ }).tap();
  await page.getByLabel(/New rate a year/).fill('12.25');
  await page.getByRole('button', { name: 'Save new rate' }).tap();
  await expect(section(page, 'Interest and EMIs')).toContainText('12.25% a year');
  await full(page, 'changed');

  await page.getByRole('link', { name: /Close this loan/ }).tap();
  await expect(page.getByText('Your bank app shows the exact amount')).toBeVisible();
  await full(page, 'close');
  await page.getByRole('button', { name: 'I closed this loan' }).tap();
  await expect(page.getByText('Bike loan is closed')).toBeVisible();
  await expect(section(page, 'Now get these')).toContainText('no dues certificate');
  await full(page, 'closed');
  await page.goto('/plan/loans');
  await expect(section(page, 'Finished')).toContainText('Paid off on 10 Jan 2027');
});

test('all loans in one place, in Net worth, and in the order to close them', async ({ page }) => {
  await login(page);
  const { loan } = await aLife(page);
  await loan({ name: 'Laptop', amountPaise: 6000000, rate: 14, months: 12, emiPaise: 538700, firstDue: '2026-09-12', paidBefore: 4 });
  await loan({ name: 'Bike loan', kind: 'VEHICLE', amountPaise: 9000000, rate: 11.5, months: 36, emiPaise: 296800, firstDue: '2026-07-05', paidBefore: 7 });
  await page.goto('/plan/loans');
  await expect(page.locator('.card')).toContainText('Your 2 EMIs each month');
  await expect(page.locator('.card')).toContainText('₹8,355');
  await full(page, 'loans');
  await page.getByRole('link', { name: /Which loan to close first/ }).tap();
  await expect(page.locator('.list .pic-row')).toHaveText([/1\. Laptop/, /2\. Bike loan/]);
  await full(page, 'order');
  await page.goto('/worth');
  await expect(section(page, 'You owe').getByRole('link', { name: /Loans/ })).toBeVisible();
  await expect(section(page, 'In one year').locator('.worth')).toBeVisible();
  await section(page, 'In one year').getByRole('button', { name: 'How I get this' }).tap();
  await expect(section(page, 'In one year')).toContainText('Loan interest');
  await page.goto('/dues');
  await expect(section(page, 'Pay next')).toContainText('EMI, 12 Jan, in 2 days');
  await full(page, 'dues');
  await page.goto('/plan/afford');
  await expect(section(page, 'How I get this')).toContainText('EMIs');
});

test('can I take this EMI, with my own month in it', async ({ page }) => {
  await login(page);
  await page.goto('/plan/loans/check');
  await expect(page.getByRole('link', { name: /Add your salary/ })).toBeVisible();
  const { loan } = await aLife(page);
  await loan({ name: 'Laptop', amountPaise: 6000000, rate: 14, months: 12, emiPaise: 538700, firstDue: '2026-09-12', paidBefore: 4 });
  await page.goto('/plan/loans/check');
  await page.getByLabel('You borrow').fill('40000');
  await expect(page.locator('.card')).toContainText('₹3,591');
  const fits = section(page, 'It fits your month');
  await expect(fits).toContainText('29% of your income');
  await fits.getByRole('button', { name: 'How I get this' }).tap();
  await expect(fits.locator('.list')).toContainText('−₹8,000');
  await full(page, 'check');
  await page.getByRole('switch', { name: /It is a flat rate/ }).tap();
  await expect(page.getByText('So 14% flat is really')).toBeVisible();
  await page.getByLabel('You borrow').fill('200000');
  await expect(page.getByRole('heading', { name: 'It does not fit your month' })).toBeVisible();
  await expect(page.locator('.card')).toContainText('₹28,000'); // 14% of ₹2,00,000 for a year
  await full(page, 'check-no');

  await page.goto('/plan/loans/no-cost');
  await page.getByLabel('Discount you lose if you take EMI').fill('1000');
  await expect(page.locator('.card')).toContainText('It really costs you₹1,463');
  await expect(page.locator('.card')).toContainText('₹5,000');
  await full(page, 'no-cost');
  await page.getByRole('link', { name: 'I took it, add this loan' }).tap();
  await expect(page.getByLabel('You borrowed')).toHaveValue('30000');
  await expect(page.locator('.card')).toContainText('₹5,000');
});
