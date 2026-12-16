import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

const WCAG_21_AA = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];
const COMPANY_A = '0190f0d6-0000-7000-8000-0000000000c1';
const EVENT_ID = '0190f0d6-0000-7000-8000-000000000e01';

async function mockCalendarApi(page: Page): Promise<void> {
  const occurrences = [
    {
      occurrenceKey: `${EVENT_ID}:1`,
      eventId: EVENT_ID,
      referenceId: EVENT_ID,
      sourceType: 'COMPANY_EVENT',
      title: 'Họp giao ban đầu tuần',
      description: 'Cập nhật tiến độ sản xuất',
      location: 'Phòng họp A',
      startAt: '2026-03-15T02:00:00Z',
      endAt: '2026-03-15T03:00:00Z',
      allDay: false,
      recurrenceRule: 'WEEKLY',
      remindMinutesBefore: 15,
      editable: true,
    },
    {
      occurrenceKey: 'holiday:2026-03-15',
      eventId: null,
      referenceId: 'hol-1',
      sourceType: 'HOLIDAY',
      title: 'Ngày hội công ty',
      description: null,
      location: null,
      startAt: '2026-03-15T00:00:00Z',
      endAt: '2026-03-15T16:59:59Z',
      allDay: true,
      recurrenceRule: 'NONE',
      remindMinutesBefore: null,
      editable: false,
    },
  ];

  await page.route('**/api/v1/auth/csrf', (route) => route.fulfill({ status: 204 }));
  await page.route('**/api/v1/auth/me', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        id: '0190f0d6-0000-7000-8000-000000000001',
        email: 'hr@hrmpig.vn',
        systemAdmin: false,
        companies: [
          {
            companyId: COMPANY_A,
            permissions: [
              'CALENDAR:VIEW',
              'CALENDAR:CREATE',
              'CALENDAR:UPDATE',
              'CALENDAR:DELETE',
              'EMPLOYEES:UPDATE',
              'DOCUMENTS:UPDATE',
            ],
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
  await page.route('**/api/v1/companies/*/notifications/unread-count', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ count: 0 }),
    }),
  );
  await page.route('**/api/v1/companies/*/notifications**', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }),
    }),
  );
  await page.route('**/api/v1/companies/*/units', (route) =>
    route.fulfill({ status: 200, contentType: 'application/json', body: '[]' }),
  );
  await page.route('**/api/v1/companies/*/employees**', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ content: [], page: 0, size: 100, totalElements: 0, totalPages: 0 }),
    }),
  );
  await page.route(`**/api/v1/companies/${COMPANY_A}/calendar/events**`, (route) => {
    if (route.request().method() === 'POST') {
      return route.fulfill({
        status: 201,
        contentType: 'application/json',
        body: JSON.stringify({
          id: '0190f0d6-0000-7000-8000-000000000e99',
          companyId: COMPANY_A,
          scope: 'PERSONAL',
          ownerAccountId: '0190f0d6-0000-7000-8000-000000000001',
          title: 'Kiểm tra kho thức ăn',
          description: null,
          location: null,
          startAt: '2026-03-15T02:00:00Z',
          endAt: '2026-03-15T03:00:00Z',
          allDay: false,
          recurrenceRule: 'NONE',
          recurrenceUntil: null,
          remindMinutesBefore: 15,
          audienceType: 'SELF',
          units: [],
          employees: [],
          editable: true,
          version: 0,
        }),
      });
    }
    const url = new URL(route.request().url());
    const layers = url.searchParams.getAll('layers');
    const filtered =
      layers.length === 0
        ? occurrences
        : occurrences.filter((item) => layers.includes(item.sourceType));
    return route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(filtered),
    });
  });
  await page.route(`**/api/v1/calendar/events/${EVENT_ID}`, (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        id: EVENT_ID,
        companyId: COMPANY_A,
        scope: 'COMPANY',
        ownerAccountId: '0190f0d6-0000-7000-8000-000000000001',
        title: 'Họp giao ban đầu tuần',
        description: 'Cập nhật tiến độ sản xuất',
        location: 'Phòng họp A',
        startAt: '2026-03-15T02:00:00Z',
        endAt: '2026-03-15T03:00:00Z',
        allDay: false,
        recurrenceRule: 'WEEKLY',
        recurrenceUntil: null,
        remindMinutesBefore: 15,
        audienceType: 'COMPANY',
        units: [],
        employees: [],
        editable: true,
        version: 0,
      }),
    }),
  );
}

async function expectNoViolations(page: Page): Promise<void> {
  const result = await new AxeBuilder({ page }).withTags(WCAG_21_AA).analyze();
  expect(result.violations).toEqual([]);
}

test('hr and employee calendar journey passes axe in light and dark mode', async ({ page }) => {
  await mockCalendarApi(page);
  await page.setViewportSize({ width: 1280, height: 800 });

  for (const colorScheme of ['light', 'dark'] as const) {
    await page.emulateMedia({ colorScheme, reducedMotion: 'reduce' });
    await page.goto('/calendar?date=2026-03-15');
    await expect(page.getByRole('heading', { name: 'Lịch' })).toBeVisible();
    await expect(page.getByText('Họp giao ban đầu tuần').first()).toBeVisible();
    await expectNoViolations(page);
  }

  await page.getByText('Tuần', { exact: true }).click();
  await page.getByText('Ngày', { exact: true }).click();
  await expect(page.getByText('Ngày hội công ty').first()).toBeVisible();

  await page.getByRole('checkbox', { name: 'Lễ', exact: true }).click();
  await expect(page.getByText('Ngày hội công ty')).toHaveCount(0);

  await page.getByText('Họp giao ban đầu tuần').first().click();
  await expect(page.getByRole('dialog')).toContainText('Phòng họp A');
  await page.getByRole('button', { name: 'Đóng' }).click();

  await page.getByRole('button', { name: /Sự kiện/ }).click();
  const modal = page.getByRole('dialog');
  await modal.getByLabel('Tiêu đề').fill('Kiểm tra kho thức ăn');
  await modal.getByRole('button', { name: 'Lưu sự kiện' }).click();
  await expect(page.getByText(/Đã tạo sự kiện/)).toBeVisible();
});
