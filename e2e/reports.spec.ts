import { expect } from '@playwright/test';
import { readFile } from 'node:fs/promises';
import { login, noSidewaysScroll, setClock, test } from './helpers';

const full = (name: string) => ({ path: `e2e/screenshots/phase-8/${name}-${test.info().project.name}.png`, fullPage: true, scale: 'css' as const });

const SHEET = `Date,Amount,Category,Account,Note
01/12/2026,38000,Salary,ICICI,December salary
05/12/2026,1240,Food,ICICI,Groceries
12/12/2026,650,Travel,Cash,Petrol
01/01/2027,40000,Salary,ICICI,January salary
02/01/2027,1600,Shopping,ICICI,Shoes
03/01/2027,900,Bills,Union Bank,Recharge
05/01/2027,420,Food,Cash,Dinner with a very long note about who came and what we ate that evening
08/01/2027,15,Food,Cash,Tea
08/01/2027,15,Food,Cash,Tea
09/01/2027,250,Pets,Cash,Dog food
32/01/2027,99,Food,Cash,Wrong day
`;

test('import a sheet, see the report, take it back', async ({ page }) => {
  await login(page);
  await page.goto('/settings/import');
  await page.screenshot(full('import'));
  await page.setInputFiles('input[type=file]', { name: 'my-sheet.csv', mimeType: 'text/csv', buffer: Buffer.from(SHEET) });
  await expect(page.locator('.card .big')).toHaveText('10');
  await expect(page.getByText('I could not read the date')).toBeVisible();
  await page.getByRole('checkbox', { name: /Groceries/ }).tap();
  await expect(page.locator('.card .big')).toHaveText('9');
  await page.getByRole('checkbox', { name: /Groceries/ }).tap();
  await noSidewaysScroll(page);
  await page.screenshot(full('import-preview'));
  await page.getByRole('button', { name: 'Save 10 entries' }).tap();
  await expect(page.getByText('1 need a category from you.')).toBeVisible();

  await page.goto('/reports');
  await expect(page.locator('.card')).toContainText('₹40,000');
  await expect(page.locator('.card .big')).toHaveText('₹36,800');
  await expect(page.locator('.card')).toContainText('92% of income');
  await page.getByRole('button', { name: 'Show all numbers' }).tap();
  await expect(page.locator('.numbers tbody tr')).toHaveCount(5);
  await noSidewaysScroll(page);
  await page.screenshot(full('month'));
  await page.getByRole('button', { name: 'Week' }).tap();
  await expect(page.locator('.bars > button')).toHaveCount(7);
  await page.getByRole('button', { name: 'Month' }).tap();
  await page.getByRole('button', { name: 'Earlier' }).tap();
  await expect(page.locator('.period h2')).toHaveText('December 2026');
  await expect(page.locator('.card')).toContainText('₹1,890');
  await page.getByRole('link', { name: /Food/ }).tap();
  await expect(page.getByText('Groceries')).toBeVisible();
  await expect(page.getByText('Dinner')).toHaveCount(0);

  // The same file again adds nothing, and an export can be read back.
  await page.goto('/settings/import');
  await page.setInputFiles('input[type=file]', { name: 'my-sheet.csv', mimeType: 'text/csv', buffer: Buffer.from(SHEET) });
  await expect(page.getByRole('button', { name: 'Nothing new to save' })).toBeDisabled();
  await page.goto('/settings/backup');
  const [download] = await Promise.all([page.waitForEvent('download'), page.getByRole('link', { name: 'Export to Excel' }).tap()]);
  const file = await readFile(await download.path());
  await page.goto('/settings/import');
  await page.setInputFiles('input[type=file]', { name: 'money.xlsx', mimeType: 'application/octet-stream', buffer: file });
  await expect(page.locator('.card .big')).toHaveText('0');
});

test('a year with a net worth line, and a statement that needs an account', async ({ page }) => {
  await login(page);
  await page.goto('/settings/import');
  await page.getByLabel(/Paste the whole note/).fill('Txn Date,Narration,Debit,Credit\n02/01/2027,SHOP ONE,250.00,\n03/01/2027,SOMEONE,,100.00\n');
  await page.getByRole('button', { name: 'Read this note' }).tap();
  await expect(page.getByText('Which account is this?')).toBeVisible();
  await page.getByRole('button', { name: 'slice' }).tap();
  await page.getByRole('button', { name: 'Save 2 entries' }).tap();
  await expect(page.getByText('2 entries saved').first()).toBeVisible();
  await page.getByRole('button', { name: 'Undo' }).tap();
  await expect(page.getByText('Undone')).toBeVisible();
  for (const month of ['01', '02', '03', '04']) {
    await setClock(page, `2027-${month}-28T06:30:00Z`);
    await page.request.post('/api/test/midnight');
    await page.goto('/settings/import');
    await page.getByLabel(/Paste the whole note/).fill(`Date,Amount,Category,Account,Note\n0${Number(month)}/${month}/2027,${month === '03' ? 9000 : 30000},Salary,ICICI,pay\n10/${month}/2027,${Number(month) * 4000},Shopping,ICICI,things`);
    await page.getByRole('button', { name: 'Read this note' }).tap();
    await page.getByRole('button', { name: 'Save 2 entries' }).tap();
    await expect(page.getByText('2 entries saved').first()).toBeVisible();
    await page.request.post('/api/test/midnight');
  }
  await page.goto('/reports?period=YEAR');
  await expect(page.locator('.bars > button')).toHaveCount(12);
  await noSidewaysScroll(page);
  await page.screenshot(full('year'));
  await page.goto('/worth');
  await expect(page.locator('.worth-line')).toBeVisible();
  await expect(page.locator('.card')).toContainText('₹14,000 more this month');
  await noSidewaysScroll(page);
  await page.screenshot({ path: `e2e/screenshots/phase-13/worth-line-${test.info().project.name}.png`, fullPage: true, scale: 'css' });
});
