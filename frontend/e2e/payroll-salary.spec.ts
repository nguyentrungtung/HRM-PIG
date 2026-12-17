import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const UNIT_ID = '0190f0d6-0000-7000-8000-0000000000u1';
const EMP_ID = '0190f0d6-0000-7000-8000-0000000000e1';
const WCAG_21_AA = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];

const EMPLOYEE_RECORD = {
  id: EMP_ID,
  code: 'PIG00001',
  companyId: COMPANY_ID,
  unitId: UNIT_ID,
  fullName: 'Nguyễn Văn X',
  dateOfBirth: '1992-05-01',
  gender: 'MALE',
  nationalId: '012345678901',
  phone: '0912345678',
  email: 'x@congty.vn',
  hireDate: '2024-01-02',
  jobTitle: 'Chuyên viên',
  bankAccount: '0011223344',
  dependents: [],
  education: [],
  status: 'ACTIVE',
  sensitiveMasked: false,
  version: 0,
  customValues: {},
};

async function installMocks(
  page: Page,
  options: { permissions: string[]; viewSensitive: boolean; onSalaryGet?: () => void },
): Promise<void> {
  const json = (body: unknown, status = 200) => ({
    status,
    contentType: 'application/json',
    body: JSON.stringify(body),
  });
  const initialSalary = {
    id: 'sal-1',
    companyId: COMPANY_ID,
    employeeId: EMP_ID,
    effectiveFrom: '2026-01-01',
    baseSalary: 10_000_000,
    insuranceSalary: 10_000_000,
    taxableAllowance: 1_000_000,
    nonTaxableAllowance: 730_000,
    allowanceDetail: 'Ăn trưa 730k',
    dependentsCount: 1,
    bankAccount: '0011223344',
    bankName: 'Vietcombank',
    bankBranch: 'Hà Nội',
    note: 'Lương đầu kỳ',
    version: 0,
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
  };
  let history = [initialSalary];

  await page.route('**/api/v1/**', (r) => r.fulfill(json({ count: 0, content: [], items: [] })));
  await page.route('**/api/v1/auth/csrf', (r) => r.fulfill({ status: 204 }));
  await page.route('**/api/v1/auth/me', (r) =>
    r.fulfill(
      json({
        id: 'u-1',
        email: 'hr@example.com',
        systemAdmin: false,
        companies: [
          {
            companyId: COMPANY_ID,
            roleId: 'r-1',
            roleName: options.viewSensitive ? 'HR' : 'Quản lý',
            scope: 'COMPANY',
            unitId: null,
            viewSensitive: options.viewSensitive,
            permissions: options.permissions,
          },
        ],
        scope: {
          wholeGroup: false,
          companies: { [COMPANY_ID]: { wholeCompany: true, unitIds: [], self: false } },
        },
      }),
    ),
  );
  await page.route('**/api/v1/companies', (r) =>
    r.fulfill(
      json([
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
    ),
  );
  await page.route(`**/api/v1/companies/${COMPANY_ID}/units`, (r) =>
    r.fulfill(json([{ id: UNIT_ID, code: 'P1', name: 'Phòng A', type: 'DEPARTMENT' }])),
  );
  await page.route('**/api/v1/employees/custom-fields**', (r) => r.fulfill(json([])));
  await page.route(`**/api/v1/employees/${EMP_ID}`, (r) => r.fulfill(json(EMPLOYEE_RECORD)));
  await page.route(`**/api/v1/companies/${COMPANY_ID}/employees/${EMP_ID}/salaries**`, (r) => {
    if (r.request().method() === 'GET') {
      options.onSalaryGet?.();
      return r.fulfill(
        json({
          employeeId: EMP_ID,
          asOf: '2026-04-30',
          effective: history[0] ?? null,
          history,
        }),
      );
    }
    if (r.request().method() === 'POST') {
      const created = {
        ...initialSalary,
        id: 'sal-2',
        effectiveFrom: '2026-04-01',
        baseSalary: 12_000_000,
        insuranceSalary: 11_000_000,
      };
      history = [created, ...history];
      return r.fulfill(json(created, 201));
    }
    return r.fulfill({ status: 204 });
  });
}

async function expectNoA11yViolations(page: Page): Promise<void> {
  const result = await new AxeBuilder({ page }).withTags(WCAG_21_AA).analyze();
  expect(result.violations).toEqual([]);
}

test('HR views/adds salary milestone on EmployeePage and accesses opening imports with WCAG AA', async ({
  page,
}) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.setViewportSize({ width: 1280, height: 800 });
  await installMocks(page, {
    viewSensitive: true,
    permissions: [
      'EMPLOYEES:VIEW',
      'EMPLOYEES:CREATE',
      'EMPLOYEES:UPDATE',
      'PAYROLL:VIEW',
      'PAYROLL:CREATE',
      'PAYROLL:UPDATE',
      'PAYROLL:DELETE',
      'SENSITIVE:VIEW',
      'ASSETS:CREATE',
    ],
  });

  await page.goto(`/employees/${EMP_ID}`);
  const salaryTab = page.getByRole('tab', { name: 'Lương' });
  await expect(salaryTab).toBeVisible();
  await salaryTab.click();

  await expect(page.getByText('Mức lương đang áp dụng')).toBeVisible();
  await expect(page.getByText('10.000.000 đ').first()).toBeVisible();
  await expectNoA11yViolations(page);

  await page.getByRole('button', { name: 'Thêm mốc lương' }).click();
  const dialog = page.getByRole('dialog');
  await expect(dialog).toBeVisible();
  await dialog.getByLabel('Lương cơ bản').fill('12000000');
  await dialog.getByLabel('Lương đóng BH').fill('11000000');
  await dialog.getByRole('button', { name: 'Lưu' }).click();
  await expect(page.getByText('12.000.000 đ').first()).toBeVisible();

  await page.getByRole('button', { name: 'Chế độ tối' }).click();
  await expectNoA11yViolations(page);

  await page.goto('/employees/imports');
  await expect(page.getByText('Nhập thông tin lương đầu kỳ')).toBeVisible();
  await expect(page.getByText('Nhập tài sản đang cấp phát đầu kỳ')).toBeVisible();
  await expectNoA11yViolations(page);
});

test('Manager without SENSITIVE:VIEW sees no Lương tab and triggers zero salary requests', async ({
  page,
}) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.setViewportSize({ width: 1280, height: 800 });
  let salaryRequests = 0;
  await installMocks(page, {
    viewSensitive: false,
    permissions: ['EMPLOYEES:VIEW', 'PAYROLL:VIEW'],
    onSalaryGet: () => {
      salaryRequests += 1;
    },
  });

  await page.goto(`/employees/${EMP_ID}`);
  await expect(page.getByRole('heading', { name: /Nguyễn Văn X/ })).toBeVisible();
  await expect(page.getByRole('tab', { name: 'Lương' })).toHaveCount(0);
  expect(salaryRequests).toBe(0);
});
