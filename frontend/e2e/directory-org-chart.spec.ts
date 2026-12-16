import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

const WCAG_21_AA = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];

const COMPANY_A = '0190f0d6-0000-7000-8000-0000000000c1';
const COMPANY_B = '0190f0d6-0000-7000-8000-0000000000c2';
const BRANCH_A = '0190f0d6-0000-7000-8000-0000000000a1';
const DEPT_A = '0190f0d6-0000-7000-8000-0000000000a2';
const TEAM_A = '0190f0d6-0000-7000-8000-0000000000a3';
const UNIT_B = '0190f0d6-0000-7000-8000-0000000000b1';

const ORG_CHART = {
  companies: [
    { id: COMPANY_A, code: 'PIG', name: 'Công ty Chăn nuôi PIG', employeeCount: 12 },
    { id: COMPANY_B, code: 'FEED', name: 'Công ty Thức ăn chăn nuôi FEED', employeeCount: 5 },
  ],
  units: [
    {
      id: BRANCH_A,
      companyId: COMPANY_A,
      parentId: null,
      code: 'CN-HN',
      name: 'Chi nhánh Hà Nội',
      type: 'BRANCH',
      headEmployeeId: '0190f0d6-0000-7000-8000-0000000001e1',
      headName: 'Trần Giám Đốc',
      directEmployeeCount: 2,
      totalEmployeeCount: 12,
    },
    {
      id: DEPT_A,
      companyId: COMPANY_A,
      parentId: BRANCH_A,
      code: 'KD',
      name: 'Phòng Kinh doanh',
      type: 'DEPARTMENT',
      headEmployeeId: null,
      headName: null,
      directEmployeeCount: 4,
      totalEmployeeCount: 10,
    },
    {
      id: TEAM_A,
      companyId: COMPANY_A,
      parentId: DEPT_A,
      code: 'KD-MB',
      name: 'Tổ Miền Bắc',
      type: 'DEPARTMENT',
      headEmployeeId: '0190f0d6-0000-7000-8000-0000000001e2',
      headName: 'Lê Tổ Trưởng',
      directEmployeeCount: 6,
      totalEmployeeCount: 6,
    },
    {
      id: UNIT_B,
      companyId: COMPANY_B,
      parentId: null,
      code: 'SX',
      name: 'Phòng Sản xuất',
      type: 'DEPARTMENT',
      headEmployeeId: null,
      headName: null,
      directEmployeeCount: 5,
      totalEmployeeCount: 5,
    },
  ],
};

const ENTRIES = [
  {
    id: '0190f0d6-0000-7000-8000-0000000001e3',
    fullName: 'Nguyễn Văn Ánh',
    jobTitle: 'Chuyên viên kinh doanh',
    unitId: DEPT_A,
    unitName: 'Phòng Kinh doanh',
    companyId: COMPANY_A,
    companyName: 'Công ty Chăn nuôi PIG',
    email: 'anh.nguyen@hrmpig.vn',
    phone: '0901234567',
    concurrentPosts: [{ unitId: UNIT_B, unitName: 'Phòng Sản xuất', jobTitle: 'Cố vấn sản xuất' }],
  },
  {
    id: '0190f0d6-0000-7000-8000-0000000001e4',
    fullName: 'Phạm Kiêm Nhiệm',
    jobTitle: 'Kỹ sư quy trình',
    unitId: UNIT_B,
    unitName: 'Phòng Sản xuất',
    companyId: COMPANY_B,
    companyName: 'Công ty Thức ăn chăn nuôi FEED',
    email: 'pham.kiemnhiem@hrmpig.vn',
    phone: '0912345678',
    concurrentPosts: [{ unitId: DEPT_A, unitName: 'Phòng Kinh doanh', jobTitle: 'Phó phòng' }],
  },
];

async function mockApi(page: Page): Promise<void> {
  await page.route('**/api/v1/auth/me', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        id: '0190f0d6-0000-7000-8000-000000000001',
        email: 'employee@example.com',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_A, permissions: [] }],
        scope: { wholeGroup: false, companies: {} },
      }),
    }),
  );
  await page.route('**/api/v1/companies', (route) =>
    route.fulfill({ status: 200, contentType: 'application/json', body: '[]' }),
  );
  await page.route('**/api/v1/org-chart**', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(ORG_CHART),
    }),
  );
  await page.route('**/api/v1/directory**', (route) => {
    const url = new URL(route.request().url());
    const unitId = url.searchParams.get('unitId');
    const q = (url.searchParams.get('q') ?? '').toLowerCase();
    const content = ENTRIES.filter((entry) => {
      if (
        unitId &&
        entry.unitId !== unitId &&
        !entry.concurrentPosts.some((p) => p.unitId === unitId)
      ) {
        return false;
      }
      if (q && !entry.fullName.toLowerCase().includes(q) && !q.includes('van anh')) {
        return false;
      }
      return true;
    });
    return route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        content,
        page: 0,
        size: 20,
        totalElements: content.length,
        totalPages: content.length > 0 ? 1 : 0,
      }),
    });
  });
}

async function expectNoViolations(page: Page): Promise<void> {
  const result = await new AxeBuilder({ page }).withTags(WCAG_21_AA).analyze();
  expect(result.violations).toEqual([]);
}

test('employeeViewsDirectoryAndOrgChart', async ({ page }) => {
  await mockApi(page);
  await page.setViewportSize({ width: 1280, height: 800 });

  for (const colorScheme of ['light', 'dark'] as const) {
    await page.emulateMedia({ colorScheme, reducedMotion: 'reduce' });

    await page.goto('/directory');
    await expect(page.getByRole('heading', { name: 'Danh bạ nội bộ' })).toBeVisible();
    await expect(page.getByText('Nguyễn Văn Ánh')).toBeVisible();
    await expect(page.getByText('Phạm Kiêm Nhiệm')).toBeVisible();
    await expectNoViolations(page);

    await page.goto('/org-chart');
    await expect(page.getByRole('heading', { name: 'Sơ đồ tổ chức' })).toBeVisible();
    await expect(page.getByText('Công ty Chăn nuôi PIG')).toBeVisible();
    await expect(page.getByText('Chưa có trưởng đơn vị').first()).toBeVisible();
    await expectNoViolations(page);

    // Open unit drawer and follow link to Directory
    await page.getByRole('button', { name: /^Phòng Kinh doanh/ }).click();
    const drawer = page.getByRole('dialog');
    await expect(drawer).toBeVisible();
    await expect(drawer.getByText('Phạm Kiêm Nhiệm')).toBeVisible();
    await expectNoViolations(page);

    await drawer.getByRole('link', { name: 'Xem trong Danh bạ' }).click();
    await expect(page).toHaveURL(new RegExp(`/directory\\?unitId=${DEPT_A}`));
  }
});

test('mobileOrgChartAt360pxIsUsableAndAccessible', async ({ page }) => {
  await mockApi(page);
  await page.setViewportSize({ width: 360, height: 800 });
  await page.emulateMedia({ colorScheme: 'light', reducedMotion: 'reduce' });

  await page.goto('/org-chart');
  await expect(page.getByRole('heading', { name: 'Sơ đồ tổ chức' })).toBeVisible();
  await expect(page.getByText('Tổ Miền Bắc')).toBeVisible();

  // Collapse all, then search "mien bac" to auto-expand ancestors and highlight
  await page.getByRole('button', { name: 'Thu gọn tất cả' }).click();
  await expect(page.getByText('Tổ Miền Bắc')).not.toBeVisible();

  await page.getByRole('searchbox').fill('mien bac');
  const match = page.getByRole('button', { name: /^Tổ Miền Bắc/ });
  await expect(match).toBeVisible();
  await expect(match).toHaveAttribute('data-highlighted', 'true');

  const scrollsSideways = await page.evaluate(
    () => document.documentElement.scrollWidth > document.documentElement.clientWidth,
  );
  expect(scrollsSideways).toBe(false);
  await expectNoViolations(page);

  // Also check dark mode at 360px
  await page.emulateMedia({ colorScheme: 'dark', reducedMotion: 'reduce' });
  await page.goto('/org-chart');
  await expect(page.getByRole('heading', { name: 'Sơ đồ tổ chức' })).toBeVisible();
  await expectNoViolations(page);
});
