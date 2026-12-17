import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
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

class FakeEventSource {
  static instances: FakeEventSource[] = [];
  readonly url: string;
  readonly withCredentials: boolean;
  closed = false;
  onerror: ((ev: Event) => void) | null = null;
  private listeners = new Map<string, Set<(ev: Event) => void>>();

  constructor(url: string | URL, init?: EventSourceInit) {
    this.url = String(url);
    this.withCredentials = init?.withCredentials ?? false;
    FakeEventSource.instances.push(this);
  }

  addEventListener(type: string, listener: (ev: Event) => void): void {
    const bucket = this.listeners.get(type) ?? new Set<(ev: Event) => void>();
    bucket.add(listener);
    this.listeners.set(type, bucket);
  }

  removeEventListener(type: string, listener: (ev: Event) => void): void {
    this.listeners.get(type)?.delete(listener);
  }

  emit(type: string, data: string): void {
    const ev = new MessageEvent(type, { data });
    this.listeners.get(type)?.forEach((fn) => {
      fn(ev);
    });
  }

  fail(): void {
    const ev = new Event('error');
    this.onerror?.(ev);
    this.listeners.get('error')?.forEach((fn) => {
      fn(ev);
    });
  }

  close(): void {
    this.closed = true;
  }
}

const originalEventSource = globalThis.EventSource;

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
beforeEach(() => {
  FakeEventSource.instances = [];
  (globalThis as unknown as { EventSource: typeof FakeEventSource }).EventSource = FakeEventSource;
});
afterEach(() => {
  server.resetHandlers();
  (globalThis as unknown as { EventSource: typeof EventSource }).EventSource = originalEventSource;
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

function renderAt(path: string): ReturnType<typeof render> {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  return render(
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

  it(
    'updates bell via SSE without toast and closes stream on unmount (TC-08)',
    async () => {
      const items: NotificationItem[] = [];
      server.use(...baseHandlers([], items));

      const view = renderAt('/notifications');
      await waitFor(() => {
        expect(FakeEventSource.instances.length).toBe(1);
      });
      const stream = FakeEventSource.instances[0];
      expect(stream).toBeDefined();
      expect(stream?.url).toBe(`${api}/companies/${COMPANY_ID}/notifications/stream`);
      expect(stream?.withCredentials).toBe(true);

      stream?.emit('connected', JSON.stringify({ companyId: COMPANY_ID }));

      // Live workflow notification updates badge & list immediately without toast
      items.push({
        id: 'n-live-1',
        kind: 'REQUEST_ASSIGNED',
        title: 'Đơn nghỉ phép mới',
        body: 'Cần duyệt ngay',
        link: '/requests/r-live',
        referenceId: 'r-live',
        announcementId: null,
        readAt: null,
        createdAt: '2026-12-17T05:00:00Z',
      });
      stream?.emit(
        'notification',
        JSON.stringify({
          reason: 'CREATED',
          kind: 'REQUEST_ASSIGNED',
          notificationId: 'n-live-1',
          occurredAt: '2026-12-17T05:00:00Z',
        }),
      );
      expect(await screen.findByText('Đơn nghỉ phép mới')).toBeInTheDocument();
      expect(document.querySelector('.ant-message-notice')).toBeNull();

      // Announcement notification refreshes via jittered invalidation without toast
      items.push({
        id: 'n-live-2',
        kind: 'ANNOUNCEMENT',
        title: 'Thông báo họp quý',
        body: 'Họp toàn công ty',
        link: '/announcements/a-1',
        referenceId: null,
        announcementId: 'a-1',
        readAt: null,
        createdAt: '2026-12-17T05:01:00Z',
      });
      stream?.emit(
        'notification',
        JSON.stringify({
          reason: 'CREATED',
          kind: 'ANNOUNCEMENT',
          notificationId: null,
          occurredAt: '2026-12-17T05:01:00Z',
        }),
      );
      expect(await screen.findByText('Thông báo họp quý')).toBeInTheDocument();
      expect(document.querySelector('.ant-message-notice')).toBeNull();

      view.unmount();
      expect(stream?.closed).toBe(true);
    },
    FLOW_TIMEOUT,
  );

  it(
    'falls back on SSE error, resyncs on reconnect, and stops retrying on 401 (TC-09)',
    async () => {
      let unread = 0;
      let unauthorized = false;
      server.use(
        http.get(`${api}/companies/${COMPANY_ID}/notifications/unread-count`, () =>
          unauthorized
            ? HttpResponse.json({ code: 'COMMON_UNAUTHENTICATED' }, { status: 401 })
            : HttpResponse.json({ count: unread }),
        ),
        ...baseHandlers([]),
      );

      renderAt('/notifications');
      await waitFor(() => {
        expect(FakeEventSource.instances.length).toBe(1);
      });
      const first = FakeEventSource.instances[0];
      first?.emit('connected', JSON.stringify({ companyId: COMPANY_ID }));

      // Transient SSE failure -> closes first stream and reconnects after backoff
      unread = 3;
      first?.fail();
      expect(first?.closed).toBe(true);

      await waitFor(
        () => {
          expect(FakeEventSource.instances.length).toBe(2);
        },
        { timeout: 5_000 },
      );
      const second = FakeEventSource.instances[1];
      second?.emit('connected', JSON.stringify({ companyId: COMPANY_ID }));
      await waitFor(() => {
        expect(document.querySelector('.ant-badge-count')?.getAttribute('title')).toBe('3');
      });

      // 401 on probe stops retrying and redirects to /login via onUnauthorized
      unauthorized = true;
      second?.fail();
      expect(second?.closed).toBe(true);
      expect(await screen.findByRole('button', { name: 'Đăng nhập' })).toBeInTheDocument();
      expect(FakeEventSource.instances.length).toBe(2);
    },
    FLOW_TIMEOUT,
  );
});
