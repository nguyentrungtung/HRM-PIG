import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const EMP_ID = '0190f0d6-0000-7000-8000-0000000000e1';
const WCAG_21_AA = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];

const FORMULAS_INIT = {
  id: 'fs-1',
  companyId: COMPANY_ID,
  versionNumber: 1,
  active: true,
  note: 'Công thức chuẩn',
  createdByName: 'HR Manager',
  createdAt: '2026-12-16T09:00:00Z',
  items: [
    {
      code: 'luong_theo_cong',
      name: 'Lương theo công',
      kind: 'TAXABLE_INCOME',
      displayOrder: 1,
      expression: 'luong_co_ban / cong_chuan * cong_thuc_te',
      ast: { type: 'var', name: 'luong_co_ban', start: 0, end: 12 },
    },
  ],
};

async function installPayrollMocks(page: Page): Promise<void> {
  const json = (body: unknown, status = 200) => ({
    status,
    contentType: 'application/json',
    body: JSON.stringify(body),
  });
  // Fallback first (Playwright matches routes in LIFO order), preventing proxy 401 on unrelated shell polls.
  await page.route('**/api/v1/**', (r) => r.fulfill(json({ count: 0, content: [], items: [] })));
  await page.route('**/api/v1/auth/me', (r) =>
    r.fulfill(
      json({
        id: 'u-1',
        email: 'hr@example.com',
        systemAdmin: false,
        companies: [
          {
            companyId: COMPANY_ID,
            roleId: 'r-hr',
            roleName: 'HR',
            scope: 'COMPANY',
            unitId: null,
            viewSensitive: true,
            permissions: ['PAYROLL:VIEW', 'PAYROLL:UPDATE'],
          },
        ],
        scope: {
          wholeGroup: false,
          companies: { [COMPANY_ID]: { wholeCompany: true, unitIds: [], self: false } },
        },
      }),
    ),
  );
  await page.route('**/api/v1/auth/csrf', (r) => r.fulfill({ status: 204 }));
  await page.route('**/api/v1/companies', (r) =>
    r.fulfill(
      json([
        {
          id: COMPANY_ID,
          code: 'PIG',
          name: 'Công ty PIG',
          employeeCodePrefix: 'PIG',
          weeklyDaysOff: [7],
          approvalReminderHours: 24,
          version: 0,
        },
      ]),
    ),
  );
  await page.route('**/api/v1/companies/*/payroll-variables', (r) =>
    r.fulfill(
      json([
        {
          code: 'luong_co_ban',
          label: 'Lương cơ bản',
          group: 'SALARY',
          valueKind: 'MONEY',
          description: 'Lương hợp đồng',
        },
        {
          code: 'cong_chuan',
          label: 'Công chuẩn',
          group: 'ATTENDANCE',
          valueKind: 'NUMBER',
          description: 'Công chuẩn tháng',
        },
        {
          code: 'cong_thuc_te',
          label: 'Công thực tế',
          group: 'ATTENDANCE',
          valueKind: 'NUMBER',
          description: 'Công thực tế',
        },
      ]),
    ),
  );
  await page.route('**/api/v1/companies/*/payroll-formula-sets/active', (r) =>
    r.fulfill(json(FORMULAS_INIT)),
  );
  await page.route('**/api/v1/companies/*/payroll-formula-sets?*', (r) =>
    r.fulfill(
      json({
        content: [
          {
            id: 'fs-1',
            versionNumber: 1,
            active: true,
            note: 'Chuẩn',
            createdByName: 'HR',
            createdAt: '2026-12-16T09:00:00Z',
            itemCount: 1,
          },
        ],
        page: 0,
        size: 20,
        totalElements: 1,
        totalPages: 1,
      }),
    ),
  );
  await page.route('**/api/v1/employees?*', (r) =>
    r.fulfill(
      json({
        content: [{ id: EMP_ID, code: 'PIG00001', fullName: 'Nguyễn Văn X' }],
        page: 0,
        size: 20,
        totalElements: 1,
        totalPages: 1,
      }),
    ),
  );
  await page.route('**/api/v1/companies/*/payroll-formula-sets/dry-run', (r) =>
    r.fulfill(
      json({
        employeeId: EMP_ID,
        employeeCode: 'PIG00001',
        employeeName: 'Nguyễn Văn X',
        month: '2026-06',
        timesheetStatus: 'NONE',
        resolvedVariables: [],
        items: [
          {
            code: 'luong_theo_cong',
            name: 'Lương theo công',
            kind: 'TAXABLE_INCOME',
            displayOrder: 1,
            expression: 'luong_co_ban / cong_chuan * cong_thuc_te',
            inputsUsed: { luong_co_ban: 10000000, cong_chuan: 23, cong_thuc_te: 20 },
            amount: 8695652,
          },
        ],
      }),
    ),
  );
  await page.route('**/api/v1/companies/*/payroll-tax-tables/effective*', (r) =>
    r.fulfill(
      json({
        month: '2026-07',
        insurance: {
          id: 'tt-ins',
          companyId: COMPANY_ID,
          tableType: 'INSURANCE',
          effectiveFrom: '2026-01-01',
          note: 'BHXH 2026',
          insurance: {
            items: [
              { code: 'BHXH', employeeRatePct: 8, capAmount: 46800000 },
              { code: 'BHYT', employeeRatePct: 1.5, capAmount: 46800000 },
              { code: 'BHTN', employeeRatePct: 1, capAmount: 99200000 },
            ],
          },
          pit: null,
          familyDeduction: null,
          version: 0,
          updatedAt: '2026-01-01T00:00:00Z',
        },
        pit: null,
        familyDeduction: null,
      }),
    ),
  );
  await page.route('**/api/v1/companies/*/payroll-tax-tables?*', (r) => r.fulfill(json([])));
  await page.route('**/api/v1/companies/*/payroll-overtime-rates', (r) =>
    r.fulfill(
      json({
        companyId: COMPANY_ID,
        weekdayRate: 150,
        weeklyOffRate: 200,
        holidayRate: 300,
        version: 0,
      }),
    ),
  );
}

async function expectNoA11yViolations(page: Page): Promise<void> {
  const result = await new AxeBuilder({ page }).withTags(WCAG_21_AA).analyze();
  expect(result.violations).toEqual([]);
}

test.beforeEach(async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await installPayrollMocks(page);
});

test('payroll formula, dry-run, and tax tables pass WCAG 2.1 AA in light & dark mode', async ({
  page,
}) => {
  await page.setViewportSize({ width: 1280, height: 800 });

  await page.goto('/payroll-formula-sets');
  await expect(page.getByText('Lương theo công')).toBeVisible();
  await expectNoA11yViolations(page);

  await page.getByRole('button', { name: 'Chế độ tối' }).click();
  await expect(page.getByRole('button', { name: 'Chế độ tối' })).toHaveAttribute(
    'aria-pressed',
    'true',
  );
  await expectNoA11yViolations(page);

  await page.goto('/payroll-formula-sets/dry-run');
  await expect(page.getByRole('heading', { name: 'Chạy thử công thức lương' })).toBeVisible();
  await expectNoA11yViolations(page);

  await page.goto('/payroll-tax-tables');
  await expect(page.getByRole('heading', { name: /Bảng bảo hiểm, thuế TNCN/ })).toBeVisible();
  await expectNoA11yViolations(page);

  await page.getByRole('button', { name: 'Chế độ tối' }).click();
  await expectNoA11yViolations(page);

  await page.setViewportSize({ width: 360, height: 740 });
  await page.goto('/payroll-tax-tables');
  await expect(page.getByRole('button', { name: 'Mở menu' })).toBeVisible();
  const scrollsSideways = await page.evaluate(
    () => document.documentElement.scrollWidth > document.documentElement.clientWidth,
  );
  expect(scrollsSideways).toBe(false);
});
