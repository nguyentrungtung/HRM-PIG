import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

const WCAG_21_AA = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];
const COMPANY_A = '0190f0d6-0000-7000-8000-0000000000c1';
const UNIT_1 = '0190f0d6-0000-7000-8000-0000000000a0';

const TEN_UNITS = Array.from({ length: 10 }, (_, idx) => ({
  unitId: `0190f0d6-0000-7000-8000-0000000000a${String(idx)}`,
  unitCode: `DV${String(idx + 1)}`,
  unitName: `Đơn vị số ${String(idx + 1)}`,
  count: 20 - idx,
}));

const DASHBOARD_PAYLOAD = {
  month: '2027-03',
  periodStart: '2027-03-01',
  periodEnd: '2027-03-31',
  asOf: '2027-03-15',
  today: '2027-03-15',
  scope: 'COMPANY',
  companyId: COMPANY_A,
  unitId: null,
  kpis: { opening: 140, joined: 18, left: 3, closing: 155, turnoverRatePct: 2.03 },
  unitBreakdown: TEN_UNITS,
  genderBreakdown: { male: 85, female: 65, other: 5 },
  contractBreakdown: { probation: 12, fixedTerm: 70, indefinite: 68, noContract: 5 },
  expiringContracts: { totalCount: 0, items: [] },
  expiringDocuments: { accessible: true, totalCount: 0, items: [] },
  birthdays: { totalCount: 0, items: [] },
  pendingRequests: { accessible: true, totalCount: 0, items: [] },
  monthlyTrend: [
    { month: '2026-10', opening: 128, joined: 6, left: 2, closing: 132, turnoverRatePct: 1.54 },
    { month: '2026-11', opening: 132, joined: 5, left: 3, closing: 134, turnoverRatePct: 2.26 },
    { month: '2026-12', opening: 134, joined: 4, left: 1, closing: 137, turnoverRatePct: 0.74 },
    { month: '2027-01', opening: 137, joined: 3, left: 2, closing: 138, turnoverRatePct: 1.45 },
    { month: '2027-02', opening: 138, joined: 4, left: 2, closing: 140, turnoverRatePct: 1.44 },
    { month: '2027-03', opening: 140, joined: 18, left: 3, closing: 155, turnoverRatePct: 2.03 },
  ],
};

async function stubDashboardApi(page: Page): Promise<void> {
  await page.route('**/api/v1/auth/me', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        id: '0190f0d6-0000-7000-8000-000000000001',
        email: 'hr@example.com',
        systemAdmin: false,
        companies: [
          {
            companyId: COMPANY_A,
            permissions: ['REPORTS:VIEW', 'EMPLOYEES:VIEW', 'DOCUMENTS:VIEW', 'REQUESTS:VIEW'],
          },
        ],
        scope: { wholeGroup: false, companies: {} },
      }),
    }),
  );
  await page.route('**/api/v1/companies', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify([
        {
          id: COMPANY_A,
          code: 'PIG',
          name: 'Công ty Chăn nuôi PIG',
          employeeCodePrefix: 'PIG',
          weeklyDaysOff: [7],
          approvalReminderHours: 24,
          version: 0,
        },
      ]),
    }),
  );
  await page.route(`**/api/v1/companies/${COMPANY_A}/units`, (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(
        TEN_UNITS.map((u) => ({
          id: u.unitId,
          companyId: COMPANY_A,
          parentId: null,
          code: u.unitCode,
          name: u.unitName,
          type: 'DEPARTMENT',
        })),
      ),
    }),
  );
  await page.route('**/api/v1/reports/dashboard*', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(DASHBOARD_PAYLOAD),
    }),
  );
  await page.route('**/api/v1/companies/*/notifications/**', (route) =>
    route.fulfill({ status: 200, contentType: 'application/json', body: '{"unreadCount":0}' }),
  );
  await page.route('**/api/v1/org-chart*', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ companies: [], units: [] }),
    }),
  );
  await page.route('**/api/v1/directory*', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }),
    }),
  );
}

async function expectNoViolations(page: Page): Promise<void> {
  const result = await new AxeBuilder({ page }).withTags(WCAG_21_AA).analyze();
  expect(result.violations).toEqual([]);
}

test('renders interactive charts accessible in light and dark mode', async ({ page }) => {
  await stubDashboardApi(page);
  await page.emulateMedia({ colorScheme: 'light', reducedMotion: 'reduce' });
  await page.setViewportSize({ width: 1280, height: 900 });
  await page.goto('/');

  await expect(page.getByText('+15 so với đầu kỳ (140)')).toBeVisible();
  await expect(
    page.getByRole('heading', { name: 'Xu hướng biến động nhân sự 6 tháng' }),
  ).toBeVisible();

  // All 4 ECharts SVG roots render
  await expect(page.locator('main div[role="img"] svg')).toHaveCount(4);
  await expectNoViolations(page);

  // Dark mode contrast & SVG re-theme
  await page.emulateMedia({ colorScheme: 'dark', reducedMotion: 'reduce' });
  await expect(page.getByRole('button', { name: 'Chế độ tối' })).toHaveAttribute(
    'aria-pressed',
    'true',
  );
  await expectNoViolations(page);

  // Toggle Top 8 -> all 10 units & drill down via keyboard-accessible link
  await page.getByRole('button', { name: 'Xem tất cả (10)' }).click();
  await expect(page.getByRole('link', { name: /Đơn vị số 10 \(DV10\)/ })).toBeVisible();

  await page.getByRole('link', { name: /Đơn vị số 1 \(DV1\)/ }).click();
  await expect(page).toHaveURL(new RegExp(`/directory\\?unitId=${UNIT_1}&companyId=${COMPANY_A}`));
});

test('renders responsive dashboard without horizontal overflow at 360px', async ({ page }) => {
  await stubDashboardApi(page);
  await page.emulateMedia({ colorScheme: 'light', reducedMotion: 'reduce' });
  await page.setViewportSize({ width: 360, height: 800 });
  await page.goto('/');

  await expect(page.getByText('+15 so với đầu kỳ (140)')).toBeVisible();
  const overflows = await page.evaluate(
    () => document.documentElement.scrollWidth > document.documentElement.clientWidth,
  );
  expect(overflows).toBe(false);
  await expectNoViolations(page);
});
