import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

const CO = '0190f0d6-0000-7000-8000-0000000000c1';
const RUN_ID = '0190f0d6-0000-7000-8000-0000000000r1';
const SLIP_ID = '0190f0d6-0000-7000-8000-0000000000s1';
const WCAG = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];
const HR_PERMS = [
  'PAYROLL:VIEW',
  'PAYROLL:CREATE',
  'PAYROLL:UPDATE',
  'PAYROLL:APPROVE',
  'SENSITIVE:VIEW',
];

const json = (body: unknown) => ({
  status: 200,
  contentType: 'application/json',
  body: JSON.stringify(body),
});

const RUN = {
  id: RUN_ID,
  month: '2027-03',
  status: 'CLOSED',
  calcStatus: 'READY',
  totalEmployees: 1,
  processedEmployees: 1,
  timesheetVersion: 2,
  formulaVersion: 1,
  totalGross: 22_000_000,
  totalPit: 750_000,
  totalNet: 19_150_000,
  reopenCount: 0,
  version: 2,
  approvalSteps: [
    {
      position: 1,
      approverNames: ['Trần Giám Đốc'],
      state: 'APPROVED',
      decidedByName: 'Trần Giám Đốc',
      reason: null,
    },
  ],
};

const SLIP = {
  id: SLIP_ID,
  month: '2027-03',
  employeeCode: 'PIG001',
  employeeName: 'Nguyễn Văn An',
  unitName: 'Kỹ thuật',
  standardUnits: 22,
  paidUnits: 22,
  bonusAmount: 1_000_000,
  otherDeductionAmount: 0,
  grossAmount: 22_000_000,
  insuranceAmount: 2_100_000,
  taxableIncomeAmount: 8_900_000,
  pitAmount: 750_000,
  netAmount: 19_150_000,
  bankName: 'Vietcombank',
  bankBranch: 'Hà Nội',
  missingSalaryProfile: false,
  version: 1,
  items: [
    {
      code: 'luong_co_ban',
      name: 'Lương cơ bản',
      kind: 'TAXABLE_INCOME',
      displayOrder: 1,
      amount: 21_000_000,
    },
    { code: 'thue_tncn', name: 'Thuế TNCN', kind: 'DEDUCTION', displayOrder: 2, amount: 750_000 },
  ],
};

function buildMockRoutes(isHr: boolean): Record<string, unknown> {
  const me = {
    id: isHr ? 'u-hr' : 'u-emp',
    email: isHr ? 'hr@congty.vn' : 'nv@congty.vn',
    systemAdmin: false,
    companies: [
      {
        companyId: CO,
        roleId: 'r1',
        roleName: isHr ? 'HR' : 'Nhân viên',
        scope: isHr ? 'COMPANY' : 'SELF',
        unitId: null,
        viewSensitive: isHr,
        permissions: isHr ? HR_PERMS : [],
      },
    ],
    scope: {
      wholeGroup: false,
      companies: { [CO]: { wholeCompany: isHr, unitIds: [], self: !isHr } },
    },
  };
  return {
    '/auth/me': me,
    '/companies': [
      {
        id: CO,
        code: 'PIG',
        name: 'Công ty PIG',
        employeeCodePrefix: 'PIG',
        weeklyDaysOff: [7],
        approvalReminderHours: 24,
        version: 0,
      },
    ],
    [`/companies/${CO}/payroll-runs`]: [RUN],
    [`/companies/${CO}/payroll-runs/${RUN_ID}`]: RUN,
    [`/companies/${CO}/payroll-runs/${RUN_ID}/payslips`]: {
      content: [SLIP],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    },
    [`/companies/${CO}/payroll-runs/${RUN_ID}/payslips/${SLIP_ID}`]: SLIP,
    [`/companies/${CO}/payroll-bank-templates`]: [],
    '/my-payslips': [
      {
        id: SLIP_ID,
        month: '2027-03',
        grossAmount: 22_000_000,
        pitAmount: 750_000,
        netAmount: 19_150_000,
      },
    ],
    [`/my-payslips/${SLIP_ID}`]: SLIP,
  };
}

async function installMocks(page: Page, isHr: boolean, onPdf?: () => void): Promise<void> {
  const routes = buildMockRoutes(isHr);
  await page.route('**/api/v1/**', (r) => {
    const path = new URL(r.request().url()).pathname.replace(/^\/api\/v1/, '');
    if (path === '/auth/csrf') return r.fulfill({ status: 204 });
    if (path === `/my-payslips/${SLIP_ID}/pdf`) {
      onPdf?.();
      return r.fulfill({ status: 200, contentType: 'application/pdf', body: '%PDF-1.4' });
    }
    return r.fulfill(json(routes[path] ?? { count: 0, content: [], items: [] }));
  });
}

async function checkA11y(page: Page): Promise<void> {
  expect((await new AxeBuilder({ page }).withTags(WCAG).analyze()).violations).toEqual([]);
}

async function checkMobile(page: Page, url: string): Promise<void> {
  await page.setViewportSize({ width: 360, height: 740 });
  await page.goto(url);
  await expect(page.getByRole('button', { name: 'Mở menu' })).toBeVisible();
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth > document.documentElement.clientWidth,
    ),
  ).toBe(false);
}

test('HR payroll run workflow and employee payslip journey with WCAG AA', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.setViewportSize({ width: 1280, height: 800 });
  await installMocks(page, true);
  await page.goto('/payroll-runs');
  await expect(page.getByText('2027-03')).toBeVisible();
  await checkA11y(page);
  await page.getByRole('button', { name: 'Chi tiết' }).click();
  await expect(page.getByText('PIG001 — Nguyễn Văn An')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Xuất file chi lương' })).toBeVisible();
  await checkA11y(page);
  await page.getByRole('button', { name: 'Chế độ tối' }).click();
  await checkA11y(page);
  await checkMobile(page, `/payroll-runs/${RUN_ID}`);

  let pdfHits = 0;
  await page.unrouteAll();
  await page.setViewportSize({ width: 1280, height: 800 });
  await installMocks(page, false, () => {
    pdfHits += 1;
  });
  await page.goto('/my-payslips');
  await expect(page.getByText('19.150.000 đ').first()).toBeVisible();
  await checkA11y(page);
  await page.getByRole('button', { name: 'Tải PDF phiếu lương' }).click();
  await expect.poll(() => pdfHits).toBe(1);
  await checkMobile(page, '/my-payslips');
});
