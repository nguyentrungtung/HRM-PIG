import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

const WCAG_21_AA = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];
const COMPANY_A = '0190f0d6-0000-7000-8000-0000000000c1';
const ROOM_ID = '0190f0d6-0000-7000-8000-0000000000r1';

/** Tomorrow in Vietnam time: every slot of it is still bookable whenever the test runs. */
function day(): string {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Ho_Chi_Minh',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(new Date(Date.now() + 86_400_000));
}

function at(time: string): string {
  return new Date(`${day()}T${time}:00+07:00`).toISOString();
}

function json(body: unknown, status = 200) {
  return { status, contentType: 'application/json', body: JSON.stringify(body) };
}

async function mockMeetingRoomApi(page: Page): Promise<void> {
  const room = {
    id: ROOM_ID,
    companyId: COMPANY_A,
    name: 'Họp 1',
    capacity: 8,
    equipment: 'Máy chiếu',
    location: 'Tầng 3',
    requiresApproval: false,
    active: true,
    version: 0,
  };
  const bookings = [
    {
      id: 'b-1',
      roomId: ROOM_ID,
      title: 'Giao ban',
      bookerName: 'Trần A',
      startAt: at('09:00'),
      endAt: at('10:00'),
      status: 'CONFIRMED',
      mine: false,
    },
  ];
  await page.route('**/api/v1/auth/csrf', (route) => route.fulfill({ status: 204 }));
  await page.route('**/api/v1/auth/me', (route) =>
    route.fulfill(
      json({
        id: '0190f0d6-0000-7000-8000-000000000001',
        email: 'nv@hrmpig.vn',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_A, permissions: ['CALENDAR:VIEW'] }],
        scope: { wholeGroup: false, companies: {} },
      }),
    ),
  );
  await page.route('**/api/v1/companies', (route) =>
    route.fulfill(
      json([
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
    ),
  );
  await page.route('**/api/v1/companies/*/notifications/unread-count', (route) =>
    route.fulfill(json({ count: 0 })),
  );
  await page.route('**/api/v1/employees**', (route) =>
    route.fulfill(json({ content: [], page: 0, size: 100, totalElements: 0, totalPages: 0 })),
  );
  await page.route('**/api/v1/companies/*/meeting-rooms/schedule**', (route) =>
    route.fulfill(json({ date: day(), rooms: [room], bookings })),
  );
  await page.route('**/api/v1/companies/*/room-bookings/mine', (route) => route.fulfill(json([])));
  await page.route('**/api/v1/companies/*/room-bookings', async (route) => {
    const body = route.request().postDataJSON() as {
      title: string;
      startAt: string;
      endAt: string;
    };
    bookings.push({
      id: 'b-2',
      roomId: ROOM_ID,
      title: body.title,
      bookerName: 'Tôi',
      startAt: body.startAt,
      endAt: body.endAt,
      status: 'CONFIRMED',
      mine: true,
    });
    await route.fulfill(
      json(
        {
          id: 'b-2',
          companyId: COMPANY_A,
          roomId: ROOM_ID,
          roomName: 'Họp 1',
          title: body.title,
          description: null,
          startAt: body.startAt,
          endAt: body.endAt,
          status: 'CONFIRMED',
          bookerAccountId: '0190f0d6-0000-7000-8000-000000000001',
          bookerName: 'Tôi',
          attendees: [],
          requestId: null,
          rejectionReason: null,
          editable: true,
          version: 0,
        },
        201,
      ),
    );
  });
}

test('employee books a free meeting room slot and the grid passes axe', async ({ page }) => {
  await mockMeetingRoomApi(page);
  await page.setViewportSize({ width: 1280, height: 800 });

  for (const colorScheme of ['light', 'dark'] as const) {
    await page.emulateMedia({ colorScheme, reducedMotion: 'reduce' });
    await page.goto('/meeting-rooms');
    await expect(page.getByRole('heading', { name: 'Phòng họp' })).toBeVisible();
    await page.getByRole('button', { name: 'Ngày sau' }).click();
    await expect(page.getByTestId('room-booking-cell').first()).toContainText('Giao ban');
    const result = await new AxeBuilder({ page }).withTags(WCAG_21_AA).analyze();
    expect(result.violations).toEqual([]);
  }

  await page.getByRole('button', { name: 'Đặt Họp 1 lúc 14:00' }).click();
  const modal = page.getByRole('dialog');
  await modal.getByLabel('Tiêu đề').fill('Họp dự án');
  await modal.getByRole('button', { name: 'Lưu' }).click();
  await expect(page.getByText(/Đã đặt phòng cho "Họp dự án"/)).toBeVisible();
  await expect(
    page.getByTestId('room-booking-cell').filter({ hasText: 'Họp dự án' }),
  ).toBeVisible();
});
