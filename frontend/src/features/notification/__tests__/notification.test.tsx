import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type {
  AnnouncementDetail,
  AnnouncementItem,
  NotificationItem,
} from '../api/useNotificationApi';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const server = setupServer();
const FLOW_TIMEOUT = 20_000;

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  server.resetHandlers();
});
afterAll(() => {
  server.close();
});

function baseHandlers(permissions: string[], notifs: NotificationItem[] = []) {
  return [
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: 'acc-1',
        email: 'hr@hrm.vn',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_ID, permissions }],
        scope: { wholeGroup: false, companies: {} },
      }),
    ),
    http.get(`${api}/companies`, () =>
      HttpResponse.json([
        {
          id: COMPANY_ID,
          code: 'PIG',
          name: 'PIG',
          employeeCodePrefix: 'PIG',
          weeklyDaysOff: [6, 7],
          approvalReminderHours: 24,
          version: 0,
        },
      ]),
    ),
    http.get(`${api}/companies/${COMPANY_ID}/notifications/unread-count`, () =>
      HttpResponse.json({ count: notifs.filter((n) => !n.readAt).length }),
    ),
    http.get(`${api}/companies/${COMPANY_ID}/notifications`, () =>
      HttpResponse.json({
        content: notifs,
        page: 0,
        size: 20,
        totalElements: notifs.length,
        totalPages: 1,
      }),
    ),
  ];
}

function renderAt(path: string): void {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <AppProviders queryClient={qc}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

describe('notifications & announcements (TASK-030)', () => {
  it(
    'shows unread bell count and marks notifications read (TC-23)',
    async () => {
      const items: NotificationItem[] = [
        {
          id: 'n-1',
          kind: 'REQUEST_ASSIGNED',
          title: 'Đơn chờ duyệt',
          body: 'Nguyễn An gửi đơn',
          link: '/requests/r-1',
          referenceId: 'r-1',
          announcementId: null,
          readAt: null,
          createdAt: '2026-12-16T08:00:00Z',
        },
        {
          id: 'n-2',
          kind: 'REQUEST_REMINDER',
          title: 'Nhắc duyệt quá hạn',
          body: 'Quá hạn 24h',
          link: '/requests/r-2',
          referenceId: 'r-2',
          announcementId: null,
          readAt: null,
          createdAt: '2026-12-16T09:00:00Z',
        },
      ];
      server.use(
        ...baseHandlers([], items),
        http.post(`${api}/notifications/:id/read`, ({ params }) => {
          const hit = items.find((i) => i.id === params.id);
          if (hit) hit.readAt = '2026-12-16T10:00:00Z';
          return HttpResponse.json(hit);
        }),
        http.post(`${api}/companies/${COMPANY_ID}/notifications/read-all`, () => {
          for (const i of items) i.readAt = '2026-12-16T10:00:00Z';
          return HttpResponse.json({ updated: 2 });
        }),
      );

      renderAt('/notifications');
      const user = userEvent.setup();
      expect(await screen.findByText('Đơn chờ duyệt')).toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: 'Thông báo' }));
      expect(await screen.findByText('Xem tất cả thông báo')).toBeInTheDocument();
      const markAllBtns = screen.getAllByRole('button', { name: 'Đọc tất cả' });
      if (markAllBtns[0]) await user.click(markAllBtns[0]);
      await waitFor(() => {
        expect(screen.getAllByText('Đã đọc').length).toBeGreaterThanOrEqual(2);
      });
    },
    FLOW_TIMEOUT,
  );

  it(
    'publishes announcement with attachment and views detail (TC-24, TC-25)',
    async () => {
      const store: AnnouncementDetail[] = [];
      server.use(
        ...baseHandlers(['ANNOUNCEMENTS:CREATE']),
        http.get(`${api}/companies/${COMPANY_ID}/units`, () =>
          HttpResponse.json([{ id: 'u-1', name: 'Kỹ thuật' }]),
        ),
        http.get(`${api}/companies/${COMPANY_ID}/announcements`, () =>
          HttpResponse.json({
            content: store.map((a): AnnouncementItem => ({
              id: a.id,
              title: a.title,
              targetType: a.targetType,
              targetUnitId: a.targetUnitId,
              targetUnitName: a.targetUnitName,
              authorName: a.authorName,
              publishedAt: a.publishedAt,
              recipientCount: a.recipientCount,
              readCount: a.readCount,
              readAt: a.readAt,
            })),
            page: 0,
            size: 20,
            totalElements: store.length,
            totalPages: 1,
          }),
        ),
        http.post(`${api}/companies/${COMPANY_ID}/announcements/attachments`, () =>
          HttpResponse.json(
            {
              attachmentId: 'att-1',
              originalName: 'lich.pdf',
              contentType: 'application/pdf',
              sizeBytes: 120,
            },
            { status: 201 },
          ),
        ),
        http.post(`${api}/companies/${COMPANY_ID}/announcements`, async ({ request }) => {
          const b = (await request.json()) as {
            title: string;
            content: string;
            targetType: 'COMPANY' | 'UNIT';
            attachmentIds?: string[];
          };
          const created: AnnouncementDetail = {
            id: 'ann-1',
            title: b.title,
            content: b.content,
            targetType: b.targetType,
            targetUnitId: null,
            targetUnitName: null,
            authorName: 'Nguyễn HR',
            publishedAt: '2026-12-16T08:00:00Z',
            recipientCount: 5,
            readCount: 0,
            readAt: null,
            attachments: (b.attachmentIds ?? []).map((id) => ({
              attachmentId: id,
              originalName: 'lich.pdf',
              contentType: 'application/pdf',
              sizeBytes: 120,
            })),
          };
          store.push(created);
          return HttpResponse.json(created, { status: 201 });
        }),
        http.get(`${api}/announcements/:id`, ({ params }) =>
          HttpResponse.json(store.find((a) => a.id === params.id)),
        ),
      );

      renderAt('/announcements');
      const user = userEvent.setup();
      await user.click(await screen.findByRole('button', { name: 'Đăng thông báo' }));
      const modal = await screen.findByRole('dialog');
      await user.type(within(modal).getByLabelText('Tiêu đề'), 'Lịch nghỉ Tết');
      const editor = modal.querySelector('[contenteditable="true"]');
      if (!editor) throw new Error('missing editor');
      await user.type(editor, 'Nghỉ từ 28 Tết');
      await user.upload(
        screen.getByTestId('announcement-file-input'),
        new File(['%PDF-'], 'lich.pdf', { type: 'application/pdf' }),
      );
      expect(await screen.findByText('lich.pdf')).toBeInTheDocument();
      await user.click(within(modal).getByRole('button', { name: 'Phát hành' }));

      await user.click(await screen.findByRole('link', { name: 'Lịch nghỉ Tết' }));
      const link = await screen.findByRole('link', { name: /lich\.pdf/ });
      expect(link).toHaveAttribute('href', '/api/v1/announcements/ann-1/attachments/att-1');
    },
    FLOW_TIMEOUT,
  );

  it(
    'hides publish button for employees without ANNOUNCEMENTS:CREATE (TC-25)',
    async () => {
      server.use(
        ...baseHandlers([]),
        http.get(`${api}/companies/${COMPANY_ID}/announcements`, () =>
          HttpResponse.json({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }),
        ),
      );
      renderAt('/announcements');
      expect(await screen.findByText('Chưa có thông báo nội bộ nào')).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Đăng thông báo' })).toBeNull();
    },
    FLOW_TIMEOUT,
  );
});
