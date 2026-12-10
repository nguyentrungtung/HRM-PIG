import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

const WCAG_21_AA = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];

// Logged-in system administrator (every menu entry); the pages' own data is not needed for the frame.
test.beforeEach(async ({ page }) => {
  await page.route('**/api/v1/auth/me', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        id: '0190f0d6-0000-7000-8000-000000000001',
        email: 'admin@example.com',
        systemAdmin: true,
        permissions: [],
        scope: { wholeGroup: true, companies: {} },
      }),
    }),
  );
});

async function expectNoViolations(page: Page): Promise<void> {
  const result = await new AxeBuilder({ page }).withTags(WCAG_21_AA).analyze();
  expect(result.violations).toEqual([]);
}

test('layout has no WCAG 2.1 AA violations on desktop', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto('/khong-ton-tai');

  await expect(page.getByRole('navigation', { name: 'Menu chính' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Không tìm thấy trang' })).toBeVisible();
  await expectNoViolations(page);

  await page.getByRole('button', { name: 'Thu gọn menu' }).click();
  await expect(page.getByRole('button', { name: 'Mở rộng menu' })).toBeVisible();
  await expectNoViolations(page);
});

test('layout has no WCAG 2.1 AA violations on a 360 px screen', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 740 });
  await page.goto('/khong-ton-tai');

  await expect(page.getByRole('heading', { name: 'Không tìm thấy trang' })).toBeVisible();
  const scrollsSideways = await page.evaluate(
    () => document.documentElement.scrollWidth > document.documentElement.clientWidth,
  );
  expect(scrollsSideways).toBe(false);
  await expectNoViolations(page);

  await page.getByRole('button', { name: 'Mở menu' }).click();
  await expect(page.getByRole('navigation', { name: 'Menu chính' })).toBeVisible();
  await expectNoViolations(page);
});
