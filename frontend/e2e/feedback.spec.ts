import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page, type Route } from '@playwright/test';

const WCAG_21_AA = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';

function json(route: Route, body: unknown, status = 200): Promise<void> {
  return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

function role(id: string, name: string) {
  return {
    id,
    companyId: COMPANY_ID,
    name,
    scope: 'SELF',
    viewSensitive: false,
    permissions: [],
    version: 0,
  };
}

/** Logged-in system administrator with one company holding two roles; counts DELETE /roles/{id}. */
async function mockApi(page: Page): Promise<{ deletes: () => number }> {
  let deletes = 0;
  const roles = [role('r-emp', 'Nhân viên'), role('r-acc', 'Kế toán')];
  await page.route('**/api/v1/auth/csrf', (route) => route.fulfill({ status: 204 }));
  await page.route('**/api/v1/auth/me', (route) =>
    json(route, {
      id: '0190f0d6-0000-7000-8000-000000000001',
      email: 'admin@example.com',
      systemAdmin: true,
      permissions: [],
      scope: { wholeGroup: true, companies: {} },
    }),
  );
  await page.route('**/api/v1/companies', (route) =>
    json(route, [
      {
        id: COMPANY_ID,
        code: 'PIG',
        name: 'Công ty PIG',
        employeeCodePrefix: 'PIG',
        weeklyDaysOff: [6, 7],
        approvalReminderHours: 24,
        version: 0,
      },
    ]),
  );
  await page.route('**/api/v1/companies/*/roles', (route) => json(route, roles));
  await page.route('**/api/v1/roles/*', (route) => {
    if (route.request().method() !== 'DELETE') {
      return route.fallback();
    }
    deletes += 1;
    roles.splice(1, 1);
    return route.fulfill({ status: 204 });
  });
  await page.route('**/api/v1/health', (route) => json(route, { status: 'UP' }));
  return { deletes: () => deletes };
}

/** `within`: scan only that part — content behind a modal's dimming mask is not what the user works with. */
async function expectNoViolations(page: Page, within?: string): Promise<void> {
  const axe = new AxeBuilder({ page }).withTags(WCAG_21_AA);
  const result = await (within ? axe.include(within) : axe).analyze();
  expect(result.violations).toEqual([]);
}

test('a role is deleted only after confirming, with a toast after', async ({ page }) => {
  const api = await mockApi(page);
  // no transitions: axe must see final colours, not a button fading from disabled to enabled
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto('/roles');
  const row = page.getByRole('row', { name: /Kế toán/ });
  await expect(row).toBeVisible();
  await expect(page.getByRole('button', { name: 'Thêm vai trò' })).toBeEnabled();
  await expectNoViolations(page);

  await row.getByRole('button', { name: 'Xoá' }).click();
  const dialog = page.getByRole('dialog');
  await expect(dialog).toContainText('Xoá vai trò "Kế toán"?');
  await expect(dialog.getByRole('button', { name: 'Huỷ' })).toBeFocused();
  await expectNoViolations(page, '.ant-modal');

  await page.keyboard.press('Escape');
  await expect(dialog).toBeHidden();
  expect(api.deletes()).toBe(0);

  await row.getByRole('button', { name: 'Xoá' }).click();
  await dialog.getByRole('button', { name: 'Xoá' }).click();

  await expect(page.getByText('Đã xoá vai trò "Kế toán"')).toBeVisible();
  expect(api.deletes()).toBe(1);
});

/** Opens "Trạng thái hệ thống" with its page chunk held back, so the progress bar shows. */
test('a page with a table and a dialog passes axe in dark mode', async ({ page }) => {
  await mockApi(page);
  await page.emulateMedia({ colorScheme: 'dark', reducedMotion: 'reduce' });
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto('/roles');
  const row = page.getByRole('row', { name: /Kế toán/ });
  await expect(row).toBeVisible();
  await expect(page.getByRole('button', { name: 'Thêm vai trò' })).toBeEnabled();
  await expectNoViolations(page);

  await row.getByRole('button', { name: 'Xoá' }).click();
  await expect(page.getByRole('dialog')).toContainText('Xoá vai trò "Kế toán"?');
  await expectNoViolations(page, '.ant-modal');
});

/**
 * Goes to "Trạng thái hệ thống" while its first data (health) takes 1.5 s; the page code itself is not held back, so the
 * bar shows because of the page change and stays for the data (TASK-053 AC1, AC2).
 */
async function slowPageChange(page: Page): Promise<void> {
  await mockApi(page);
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto('/khong-ton-tai');
  await expect(page.getByRole('navigation', { name: 'Menu chính' })).toBeVisible();
  await page.route('**/api/v1/health', async (route) => {
    await new Promise((resolve) => setTimeout(resolve, 1500));
    await route.fulfill({ status: 200, contentType: 'application/json', body: '{"status":"UP"}' });
  });
  // only the group of the current page is open (TASK-056): open "Hệ thống" first
  await page.getByRole('menuitem', { name: /Hệ thống/ }).click();
  await page.getByRole('link', { name: 'Trạng thái hệ thống' }).click();
  await expect(page.getByRole('progressbar', { name: 'Đang tải trang' })).toBeVisible();
}

function barAnimation(page: Page): Promise<string> {
  return page
    .getByRole('progressbar', { name: 'Đang tải trang' })
    .locator('div')
    .evaluate((bar) => getComputedStyle(bar).animationName);
}

test('the page-change bar moves', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'no-preference' });
  await slowPageChange(page);

  expect(await barAnimation(page)).toBe('nav-progress');
});

test('the page-change bar stands still when the OS asks for reduced motion', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await slowPageChange(page);

  expect(await barAnimation(page)).toBe('none');
  await expect(page.getByRole('progressbar')).toBeHidden({ timeout: 5000 });
});
