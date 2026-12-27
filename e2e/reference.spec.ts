import { expect } from '@playwright/test';
import { noSidewaysScroll, STACK, test } from './helpers';

test.skip(!!STACK, 'The sample screens are not in the real build');

for (const width of [360, 390, 430]) {
  test(`Home with the sample numbers at ${width} px`, async ({ page }, info) => {
    await page.setViewportSize({ width, height: 844 });
    await page.goto('/__reference/home');
    await expect(page.getByText('Left to spend today')).toBeVisible();
    await expect(page.locator('.tile')).toHaveCount(8);
    await expect(page.getByRole('link', { name: 'Add budget' })).toBeVisible();
    await noSidewaysScroll(page);
    await page.evaluate(() => document.fonts.ready);
    await page.screenshot({ path: `e2e/screenshots/phase-1/home-${width}-${info.project.name}.png`, fullPage: true, scale: 'css' });
  });
}

test('the eye hides amounts from sight and from screen readers, and stays on', async ({ page }, info) => {
  await page.setViewportSize({ width: 390, height: 1922 });
  await page.goto('/__reference/home');
  const eye = page.getByRole('button', { name: 'Hide amounts' });
  await eye.tap();
  await expect(eye).toHaveAttribute('aria-pressed', 'true');
  await page.screenshot({ path: `e2e/screenshots/phase-1/home-hidden-${info.project.name}.png`, fullPage: true });
  await page.reload();
  await expect(eye).toHaveAttribute('aria-pressed', 'true');
  expect(await page.locator('body').ariaSnapshot()).not.toContain('₹');
  await eye.tap();
  expect(await page.locator('body').ariaSnapshot()).toContain('₹400');
});
