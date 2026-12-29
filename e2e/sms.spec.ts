import { expect, type Page } from '@playwright/test';
import { addExpense, API_ROOT, login, noSidewaysScroll, setLimit, shot, test } from './helpers';

// Made-up numbers and names, in the style of his real messages.
const SWIGGY = 'ICICI Bank Savings Account XX123 is debited for Rs 250.00 on 10-Jan-27 at 09:10:02 for payment to SWIGGY from UPI App. UPI Ref. No.: 222233334444. Call 18000000 for dispute.';
const TEA = SWIGGY.replace('SWIGGY', 'ANNA TEA STALL').replace('250.00', '20.00').replace('222233334444', '333344445555');
const UNION_IN = 'A/c *1234 Credited for Rs:500.00 on 10-01-2027 09:30:29 by Mob Bk ref no 444455556666 Avl Bal Rs:14500.25.Never Share OTP/PIN/CVV-Union Bank of India';

/** Makes the key on the setup page, then sends like the iPhone does: without the login. */
async function phone(page: Page) {
  await page.goto('/settings');
  await page.getByRole('link', { name: /^Bank SMS/ }).tap();
  await expect(page.getByText('Not set up yet')).toBeVisible();
  await shot(page, 5, 'setup'); // before the key exists, so no key is ever in a picture
  await page.getByRole('button', { name: 'Make my key' }).tap();
  const key = await page.getByText(/^Bearer /).textContent();
  return async (text: string, word: string) => {
    const res = await fetch(API_ROOT + '/api/ingest/sms', { method: 'POST', headers: { authorization: key!, 'content-type': 'application/json' }, body: JSON.stringify({ text }) });
    expect([res.status, await res.text()]).toEqual([202, word]);
  };
}

test('a bank SMS shows on Home, and "always" sorts the next one by itself', async ({ page }) => {
  await login(page);
  await setLimit(page, '600');
  const send = await phone(page);
  await noSidewaysScroll(page);
  await send(SWIGGY, 'saved');
  await page.clock.runFor(5000);
  await expect(page.getByText('Saved as a payment')).toBeVisible();
  await send(SWIGGY, 'duplicate');
  await send(TEA, 'to-check');
  await page.goto('/');
  await expect(page.locator('.card .big')).toHaveText('₹330');
  await expect(page.locator('.list')).toContainText('Swiggy');
  await shot(page, 5, 'home');
  await page.getByRole('link', { name: 'Payments to check' }).tap();
  await expect(page.getByText('ANNA TEA STALL')).toBeVisible();
  await expect(page.getByText('Today, 9:10 am')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Save' })).toBeDisabled();
  await page.getByRole('group', { name: 'Category' }).getByRole('button', { name: 'Food' }).tap();
  await page.getByRole('switch', { name: /Always use this/ }).tap();
  await shot(page, 5, 'check');
  await noSidewaysScroll(page);
  await page.getByRole('button', { name: 'Save' }).tap();
  await expect(page.getByText('All clear')).toBeVisible();
  await send(TEA.replace('333344445555', '333344447777'), 'saved');
  await page.goto('/settings/shops');
  await expect(page.getByRole('heading', { name: 'Shops I know' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Forget ANNA TEA STALL' })).toBeVisible();
});

test('yes or no questions: typed already, own transfer; then an unknown message', async ({ page }) => {
  await login(page);
  await addExpense(page, '20', 'Fun', 'ICICI');
  const send = await phone(page);
  await send(TEA, 'to-check');
  await page.goto('/check');
  await expect(page.getByText('Did you add this yourself already?')).toBeVisible();
  await shot(page, 5, 'check-same');
  await page.getByRole('button', { name: 'Yes, same payment' }).tap();
  await expect(page.getByText('All clear')).toBeVisible();

  await send(SWIGGY.replace('250.00', '500.00'), 'saved');
  await send(UNION_IN, 'to-check');
  await send('ICICI Bank Acct XX123 debited for Rs 75.00 on 10-Jan-27; RAVI KUMAR credited. UPI:123456789012', 'to-check');
  await page.goto('/check');
  await expect(page.getByText('Did you move this between your own accounts?')).toBeVisible();
  await page.getByRole('button', { name: 'No', exact: true }).tap();
  await page.getByRole('button', { name: 'A refund' }).tap();
  await expect(page.getByText('What was the refund for?')).toBeVisible();
  await shot(page, 5, 'check-refund');
  await page.getByRole('button', { name: 'My own transfer' }).tap();
  await expect(page.getByText('Which account did it come from?')).toBeVisible();
  await page.getByRole('button', { name: 'Income' }).tap();
  await page.getByRole('button', { name: 'Freelance' }).tap();
  await page.getByRole('button', { name: 'Save' }).tap();

  await expect(page.getByText('I could not read this message')).toBeVisible();
  await expect(page.getByText('Rs 75.00')).toBeVisible();
  await expect(page.getByText('RAVI')).toHaveCount(0);
  await shot(page, 5, 'check-unknown');
  await page.getByRole('button', { name: 'Done, remove it' }).tap();
  await expect(page.getByText('All clear')).toBeVisible();
});

test("Settings offers the bank's own balance", async ({ page }) => {
  await login(page);
  const send = await phone(page);
  await send(UNION_IN, 'to-check');
  await page.goto('/settings/accounts');
  await page.getByRole('button', { name: /Union Bank/ }).tap();
  await expect(page.getByText("Your bank's last SMS shows ₹14,000.25 more than this app counted.")).toBeVisible();
  await shot(page, 5, 'settings-balance');
  await page.getByRole('button', { name: 'Match my bank' }).tap();
  await expect(page.getByText('Balance now matches your bank')).toBeVisible();
  await page.goto('/');
  await expect(page.locator('.account', { hasText: 'Union Bank' })).toContainText('₹14,500.25');
});
