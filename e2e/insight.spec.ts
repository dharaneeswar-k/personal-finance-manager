import { expect } from '@playwright/test';
import { login, noSidewaysScroll, setLimit, test } from './helpers';

const full = (name: string) => ({ path: `e2e/screenshots/phase-9/${name}-${test.info().project.name}.png`, fullPage: true, scale: 'css' as const });

test('can I afford this, the forecast and the learning bar', async ({ page }) => {
  await login(page);
  await setLimit(page, '600');
  // Ten weeks of made-up days, through the import.
  const rows = Array.from({ length: 70 }, (_, i) => `${new Date(Date.UTC(2026, 10, 1 + i)).toISOString().slice(0, 10)},${200 + (i % 7) * 40},Food,Cash,`);
  await page.goto('/settings/import');
  await page.getByLabel(/Paste the whole note/).fill(['Date,Amount,Category,Account,Shop', '2026-12-31,50000,Salary,ICICI,', ...rows.map((r) => `${r}Tiffin centre`)].join('\n'));
  await page.getByRole('button', { name: 'Read this note' }).tap();
  await page.getByRole('button', { name: 'Save 71 entries' }).tap();
  await expect(page.getByText('71 entries saved').first()).toBeVisible();
  await page.goto('/budgets');
  await page.getByRole('link', { name: /Can I afford this/ }).tap();
  await expect(page.getByText('How I get this')).toBeVisible();
  await page.getByLabel('What does it cost?').fill('2000');
  await expect(page.getByText('Free after buying it').or(page.getByText('You would be short by'))).toBeVisible();
  await noSidewaysScroll(page);
  await page.screenshot(full('afford'));
  await page.goto('/reports');
  await expect(page.getByText('My guess of what you will spend this month')).toBeVisible();
  await page.screenshot(full('forecast'));
  await page.goto('/settings/shops');
  await expect(page.getByText('It needs 230 more payments that you sorted.')).toBeVisible();
  await page.getByText('Learning your shops').scrollIntoViewIfNeeded();
  await page.screenshot({ path: `e2e/screenshots/phase-9/learning-${test.info().project.name}.png`, scale: 'css' });
});
