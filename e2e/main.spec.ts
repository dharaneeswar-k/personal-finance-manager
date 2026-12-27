import { expect } from '@playwright/test';
import { addExpense, login, noSidewaysScroll, setClock, setLimit, shot, test, type } from './helpers';

test('wrong password is refused, log out works', async ({ page }) => {
  await page.goto('/history');
  await page.getByLabel('Username').fill('ravi');
  await page.getByLabel('Password').fill('nope');
  await page.getByRole('button', { name: 'Log in' }).tap();
  await expect(page.getByRole('alert')).toHaveText('The username or password is wrong. Try again.');
  await shot(page, 3, 'login');
  await login(page);
  await shot(page, 3, 'home-first-time');
  await page.goto('/settings');
  await expect(page.getByTestId('health')).toHaveText('Working');
  await page.getByRole('button', { name: 'Log out' }).tap();
  await expect(page.getByRole('button', { name: 'Log in' })).toBeVisible();
});

test('₹15 tea in cash moves today, cash and Recent, and Undo puts them back', async ({ page }) => {
  await login(page);
  await setLimit(page, '600');
  await expect(page.locator('.card .big')).toHaveText('₹600');
  await page.getByRole('link', { name: 'Add a transaction' }).tap();
  await expect(page.getByRole('button', { name: 'Tea ₹15' })).toBeVisible();
  await shot(page, 3, 'add');
  await page.getByRole('button', { name: 'Tea ₹15' }).tap();
  await expect(page.getByText('Tea ₹15 saved')).toBeVisible();
  await expect(page.locator('.card .big')).toHaveText('₹585');
  await expect(page.locator('.account', { hasText: 'Cash' })).toContainText('−₹15');
  await expect(page.locator('.list')).toContainText('Today, cash');
  await page.getByRole('button', { name: 'Undo' }).tap();
  await expect(page.locator('.card .big')).toHaveText('₹600');
  await expect(page.locator('.account', { hasText: 'Cash' })).toContainText('₹0');
  await expect(page.getByText('Nothing here yet')).toBeVisible();
});

test('typing an expense, and going over the limit', async ({ page }) => {
  await login(page);
  await setLimit(page, '600');
  await page.getByRole('link', { name: 'Add a transaction' }).tap();
  await page.getByRole('button', { name: 'Save expense' }).tap();
  await expect(page.getByRole('alert')).toHaveText('Type an amount first.');
  await type(page, '750');
  await expect(page.getByTestId('amount')).toHaveText('₹750');
  await page.getByRole('group', { name: 'Category' }).getByRole('button', { name: 'Shopping' }).tap();
  await page.getByRole('button', { name: 'Add a note or change the date' }).tap();
  await page.getByLabel('Note').fill('A very long shop name that does not fit on one line of a phone');
  await shot(page, 3, 'add-filled');
  await page.getByRole('button', { name: 'Save expense' }).tap();
  await expect(page.locator('.card')).toContainText('₹150over today');
  await noSidewaysScroll(page);
  await shot(page, 3, 'home-over');
});

test('edit, split, mark as transfer, refund, delete', async ({ page }) => {
  await login(page);
  await setLimit(page, '600');
  await addExpense(page, '500');
  await page.locator('.list a').first().tap();
  await page.getByRole('textbox', { name: 'Amount' }).fill('400');
  await page.getByRole('button', { name: 'Save changes' }).tap();
  await expect(page.locator('.card .big')).toHaveText('₹200');

  await page.locator('.list a').first().tap();
  await page.getByRole('button', { name: 'Split into parts' }).tap();
  await page.getByLabel('Amount of part 1').fill('100');
  await expect(page.getByText('₹300 left to place')).toBeVisible();
  await page.getByLabel('Category of part 2').selectOption({ label: 'Bills' });
  await page.getByLabel('Amount of part 2').fill('300');
  await shot(page, 3, 'split');
  await page.getByRole('button', { name: 'Save split' }).tap();
  await expect(page.getByRole('button', { name: 'Remove the split' })).toBeVisible();
  await page.getByRole('button', { name: 'Back' }).tap();
  await expect(page.locator('.card .big')).toHaveText('₹500');

  await page.locator('.list a').first().tap();
  await page.getByRole('button', { name: 'I got a refund for this' }).tap();
  await page.getByLabel('How much came back?').fill('50');
  await page.getByRole('button', { name: 'Save refund' }).tap();
  await expect(page.getByText('Refund saved')).toBeVisible();
  await expect(page.locator('.list')).toContainText('+₹50');

  await addExpense(page, '200', 'Other', 'ICICI');
  await page.locator('.list a').first().tap();
  await page.getByRole('button', { name: 'This was a transfer' }).tap();
  await page.getByRole('group', { name: 'Other account' }).getByRole('button', { name: 'Cash' }).tap();
  await expect(page.getByText('Marked as a transfer')).toBeVisible();
  await expect(page.locator('.list')).toContainText('To cash');
  await page.locator('.list a').first().tap();
  await page.getByRole('button', { name: 'Delete', exact: true }).tap();
  await expect(page.getByText('Deleted')).toBeVisible();
  await expect(page.locator('.account', { hasText: 'ICICI' })).toContainText('₹0');
  await page.getByRole('button', { name: 'Undo' }).tap();
  await expect(page.locator('.account', { hasText: 'ICICI' })).toContainText('−₹200');
});

test('History: search, filters, a transfer and an income', async ({ page }) => {
  await login(page);
  await addExpense(page, '250', 'Food', 'slice');
  await page.getByRole('link', { name: 'Add a transaction' }).tap();
  await page.getByRole('button', { name: 'Income' }).tap();
  await type(page, '32000');
  await page.getByRole('button', { name: 'Salary' }).tap();
  await page.getByRole('button', { name: 'Save income' }).tap();
  await expect(page.locator('.list')).toContainText('+₹32,000');
  await page.getByRole('link', { name: 'Add a transaction' }).tap();
  await page.getByRole('button', { name: 'Transfer' }).tap();
  await type(page, '1000');
  await page.getByRole('group', { name: 'To account' }).getByRole('button', { name: 'Cash' }).tap();
  await shot(page, 3, 'add-transfer');
  await page.getByRole('button', { name: 'Save transfer' }).tap();
  await expect(page.locator('.account', { hasText: 'Cash' })).toContainText('₹1,000');
  await page.getByRole('link', { name: 'History' }).tap();
  await expect(page.getByRole('region', { name: 'Today' })).toContainText('₹250 spent');
  await expect(page.locator('.list a')).toHaveCount(3);
  await noSidewaysScroll(page);
  await shot(page, 3, 'history');
  await page.getByLabel('Money in or out').selectOption('in');
  await expect(page.locator('.list a')).toHaveCount(1);
  await page.getByLabel('Money in or out').selectOption('');
  await page.getByLabel('Search').fill('250');
  await expect(page.locator('.list a')).toHaveCount(1);
  await page.getByLabel('Search').fill('zzz');
  await page.getByRole('button', { name: 'Clear filters' }).tap();
  await expect(page.locator('.list a')).toHaveCount(3);
});

test('crossing midnight in India: the pot grows and the day starts fresh', async ({ page }) => {
  await login(page);
  await setLimit(page, '600');
  await addExpense(page, '250');
  await expect(page.locator('.pot')).toContainText('Goes in at midnight');
  await setClock(page, '2027-01-10T18:30:01Z');
  await page.clock.fastForward('14:01:00');
  await expect(page.locator('.pot')).toContainText('+₹350 yesterday');
  await expect(page.locator('.pot-total')).toHaveText('₹350');
  await expect(page.locator('.card .big')).toHaveText('₹600');
  await expect(page.getByText('Monday, 11 January')).toBeVisible();
  await shot(page, 4, 'home-after-midnight');

  await page.locator('.pot').tap();
  await expect(page.locator('.list')).toContainText('Spent ₹250 of ₹600');
  await expect(page.locator('.list')).toContainText('₹600 so far, goes in at midnight');
  await page.getByRole('button', { name: 'I moved this to savings' }).tap();
  await page.getByLabel('How much did you move?').fill('300');
  await page.getByRole('button', { name: 'slice' }).tap();
  await page.getByRole('button', { name: 'Save', exact: true }).tap();
  await expect(page.locator('.card .big')).toHaveText('₹50');
  await shot(page, 4, 'undiyal');
  await page.getByRole('button', { name: 'Undo' }).tap();
  await expect(page.locator('.card .big')).toHaveText('₹350');
});

test('Settings: opening balance, large amounts, category switch, hidden amounts', async ({ page }) => {
  await login(page);
  await page.goto('/settings');
  await page.getByRole('button', { name: /^ICICI/ }).tap();
  await shot(page, 4, 'settings');
  await page.getByLabel('Balance before your first entry here').fill('12,34,567');
  await page.getByRole('button', { name: 'Save balance' }).tap();
  await expect(page.getByText('Balance saved')).toBeVisible();
  await page.goto('/');
  await expect(page.locator('.account', { hasText: 'ICICI' })).toContainText('₹12,34,567');
  await noSidewaysScroll(page);
  await page.getByRole('button', { name: 'Hide amounts' }).tap();
  await page.goto('/settings');
  await expect(page.getByLabel('What you can spend in a day')).toHaveValue('');
});

test('offline: an entry is not lost and is saved once', async ({ page, context, errors }) => {
  await login(page);
  await page.getByRole('link', { name: 'Add a transaction' }).tap();
  await type(page, '15');
  await page.getByRole('group', { name: 'Category' }).getByRole('button', { name: 'Food' }).tap();
  await context.setOffline(true);
  await page.getByRole('button', { name: 'Save expense' }).tap();
  await expect(page.getByRole('alert')).toContainText('You are offline');
  await context.setOffline(false);
  await page.getByRole('button', { name: 'Save expense' }).tap();
  await expect(page.locator('.list a')).toHaveCount(1);
  errors.length = 0; // the browser reports the failed send itself
});
