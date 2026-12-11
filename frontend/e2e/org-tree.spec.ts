import { expect, test, type Page } from '@playwright/test';

// TASK-056 AC7–AC8: drag and drop in a real browser (HTML5 drag events from the mouse), API mocked.
const COMPANY = '0190f0d6-0000-7000-8000-0000000000c1';
const unit = (id: string, code: string, name: string, parentId: string | null) => ({
  id,
  companyId: COMPANY,
  parentId,
  code,
  name,
  type: parentId === null ? 'BRANCH' : 'DEPARTMENT',
  version: 0,
});
const UNITS = [
  unit('0190f0d6-0000-7000-8000-0000000000a1', 'HN', 'Hà Nội', null),
  unit(
    '0190f0d6-0000-7000-8000-0000000000a2',
    'KD',
    'Kinh doanh',
    '0190f0d6-0000-7000-8000-0000000000a1',
  ),
  unit(
    '0190f0d6-0000-7000-8000-0000000000a3',
    'KT',
    'Kế toán',
    '0190f0d6-0000-7000-8000-0000000000a1',
  ),
];

async function mockApi(page: Page, moves: unknown[]): Promise<void> {
  const json = (body: unknown) => ({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify(body),
  });
  await page.route('**/api/v1/auth/me', (route) =>
    route.fulfill(
      json({
        id: '0190f0d6-0000-7000-8000-000000000001',
        email: 'admin@example.com',
        systemAdmin: true,
        permissions: [],
        scope: { wholeGroup: true, companies: {} },
      }),
    ),
  );
  await page.route('**/api/v1/auth/csrf', (route) => route.fulfill({ status: 204 }));
  await page.route('**/api/v1/companies', (route) =>
    route.fulfill(
      json([
        {
          id: COMPANY,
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
  await page.route('**/api/v1/companies/*/units', (route) => route.fulfill(json(UNITS)));
  await page.route('**/api/v1/units/*/move', async (route) => {
    moves.push({ url: route.request().url(), body: route.request().postDataJSON() as unknown });
    await route.fulfill(json(UNITS[2]));
  });
}

function row(page: Page, text: string) {
  return page.locator('.ant-tree-treenode').filter({ hasText: text });
}

test.beforeEach(async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.setViewportSize({ width: 1280, height: 800 });
});

test('drags a unit onto another with the mouse', async ({ page }) => {
  const moves: unknown[] = [];
  await mockApi(page, moves);
  await page.goto('/units');
  const from = row(page, 'Kế toán (KT)').locator('.ant-tree-node-content-wrapper');
  const onto = row(page, 'Kinh doanh (KD)').locator('.ant-tree-node-content-wrapper');
  await expect(from).toBeVisible();

  // straight up, no sideways move (Ant alone would make that a drop *next to* Kinh doanh): the middle of the row means
  // "into it", and the row is filled while the unit hovers there
  const start = await from.boundingBox();
  const box = await onto.boundingBox();
  if (!start || !box) throw new Error('no tree rows');
  await page.mouse.move(start.x + 40, start.y + start.height / 2);
  await page.mouse.down();
  await page.mouse.move(start.x + 40, box.y + box.height / 2, { steps: 8 });
  await expect(onto.locator('[data-drop]')).toHaveAttribute('data-drop', 'inside');
  await expect(onto).toHaveCSS('color', 'rgb(255, 255, 255)');
  await page.mouse.up();

  const confirm = page.getByRole('dialog', { name: 'Chuyển "Kế toán" vào "Kinh doanh"?' });
  await expect(confirm).toBeVisible();
  await confirm.getByRole('button', { name: /Chuyển/ }).click();

  await expect(page.getByText('Đã chuyển đơn vị "Kế toán"')).toBeVisible();
  expect(moves).toEqual([
    {
      url: expect.stringContaining('/units/0190f0d6-0000-7000-8000-0000000000a3/move') as unknown,
      body: { parentId: '0190f0d6-0000-7000-8000-0000000000a2' },
    },
  ]);
});

test('explains a drop that leaves the unit where it is', async ({ page }) => {
  const moves: unknown[] = [];
  await mockApi(page, moves);
  await page.goto('/units');
  const from = row(page, 'Kế toán (KT)').locator('.ant-tree-node-content-wrapper');
  await expect(from).toBeVisible();

  // Kế toán already sits under Hà Nội
  await from.dragTo(row(page, 'Hà Nội (HN)').locator('.ant-tree-node-content-wrapper'));

  await expect(
    page.getByText('"Kế toán" đã ở đây. Thả lên giữa một đơn vị khác để chuyển vào trong.'),
  ).toBeVisible();
  await expect(page.getByRole('dialog')).toHaveCount(0);
  expect(moves).toEqual([]);
});
