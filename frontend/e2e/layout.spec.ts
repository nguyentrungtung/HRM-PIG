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
        companies: [],
        scope: { wholeGroup: true, companies: {} },
      }),
    }),
  );
  // two companies: the header shows the working-company picker (TASK-057), part of every axe check below
  await page.route('**/api/v1/companies', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(COMPANIES),
    }),
  );
});

const COMPANIES = [
  { id: 'c-feed', code: 'FEED', name: 'Công ty Thức ăn chăn nuôi FEED' },
  { id: 'c-pig', code: 'PIG', name: 'Công ty Chăn nuôi PIG' },
].map((c) => ({
  ...c,
  employeeCodePrefix: c.code,
  weeklyDaysOff: [7],
  approvalReminderHours: 24,
  version: 0,
}));

test('shows the working company in the header', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto('/');
  const picker = page.getByRole('combobox', { name: 'Công ty đang làm việc' });
  await expect(page.getByRole('banner')).toContainText('Công ty Thức ăn chăn nuôi FEED');

  await picker.click();
  await page.getByRole('option', { name: 'Công ty Chăn nuôi PIG' }).click();
  await expect(page.getByRole('banner')).toContainText('Công ty Chăn nuôi PIG');

  // remembered after a reload (AC8)
  await page.reload();
  await expect(page.getByRole('banner')).toContainText('Công ty Chăn nuôi PIG');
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

test('the frame passes axe in dark mode', async ({ page }) => {
  await page.emulateMedia({ colorScheme: 'dark', reducedMotion: 'reduce' });
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto('/khong-ton-tai');

  await expect(page.getByRole('button', { name: 'Chế độ tối' })).toHaveAttribute(
    'aria-pressed',
    'true',
  );
  await expect(page.getByRole('heading', { name: 'Không tìm thấy trang' })).toBeVisible();
  await expectNoViolations(page);
});

test('the selected menu item stands out', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.route('**/api/v1/health', (route) =>
    route.fulfill({ status: 200, contentType: 'application/json', body: '{"status":"UP"}' }),
  );
  await page.goto('/system-status');

  for (const scheme of ['light', 'dark'] as const) {
    await page.emulateMedia({ colorScheme: scheme });
    const item = page
      .getByRole('navigation', { name: 'Menu chính' })
      .locator('.ant-menu-item-selected');
    await expect(item).toHaveText('Trạng thái hệ thống');
    await expect(item).toHaveCSS('background-color', 'rgb(31, 111, 235)');
    await expect(item).toHaveCSS('color', 'rgb(255, 255, 255)');
    expect(await item.evaluate((el) => getComputedStyle(el).boxShadow)).toContain('inset');
    await expectNoViolations(page);
  }
});

test('the collapsed menu opens no sub-menu by itself', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.addInitScript(() => {
    window.localStorage.setItem('layout:sider-collapsed', 'true');
  });
  await page.route('**/api/v1/companies', (route) =>
    route.fulfill({ status: 200, contentType: 'application/json', body: '[]' }),
  );
  await page.goto('/companies');

  await expect(page.getByRole('button', { name: 'Mở rộng menu' })).toBeVisible();
  // TASK-056 AC6: no group pops up over the page after login or a page change
  await expect(page.locator('.ant-menu-submenu-popup:visible')).toHaveCount(0);
  // …but a group still pops up when the user points at it
  await page.getByRole('menuitem', { name: /Phân quyền/ }).hover();
  await expect(page.getByRole('link', { name: 'Vai trò' })).toBeVisible();
  await page.mouse.move(900, 400);
  await expect(page.locator('.ant-menu-submenu-popup:visible')).toHaveCount(0);

  await page.getByRole('button', { name: 'Mở rộng menu' }).click();
  // expanded: only the group of the current page is open (AC5)
  await expect(page.locator('.ant-menu-submenu-open')).toHaveCount(1);
  await expect(page.locator('.ant-menu-submenu-open')).toContainText('Tổ chức');
});
