import { expect } from '@playwright/test';
import { addExpense, login, noSidewaysScroll, PASSWORD, shot, test } from './helpers';

test('reset my data: a wrong password keeps all, the right one starts fresh', async ({ page, errors }) => {
  await login(page);
  await addExpense(page, '45');
  await expect(page.locator('.list a')).toHaveCount(1);
  await page.goto('/settings');
  await page.getByRole('link', { name: 'Reset my data' }).tap();
  const button = page.getByRole('button', { name: 'Delete everything and start fresh' });
  await expect(button).toBeDisabled();
  await page.getByLabel('Your password').fill('wrong-password');
  await button.tap();
  await expect(page.getByRole('alert')).toHaveText('This is not your password. Try again.');
  await noSidewaysScroll(page);
  await shot(page, 21, 'reset');
  errors.length = 0; // the browser reports the refused try itself
  await page.getByLabel('Your password').fill(PASSWORD);
  await button.tap();
  await expect(page.getByText('Everything is fresh now')).toBeVisible();
  await expect(page.getByText('Hi, Ravi')).toBeVisible();
  await expect(page.locator('.list a')).toHaveCount(0);
  await page.reload();
  await expect(page.getByText('Hi, Ravi')).toBeVisible();
  await expect(page.locator('.list a')).toHaveCount(0);
  await shot(page, 21, 'after-reset');
  await addExpense(page, '20');
});
