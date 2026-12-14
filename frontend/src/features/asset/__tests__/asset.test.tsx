import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { paths } from '../../../shared/paths';
import { AssetDetailPage } from '../pages/AssetDetailPage';
import { AssetLabelsPage } from '../pages/AssetLabelsPage';
import { AssetListPage } from '../pages/AssetListPage';
import { MyAssetsPage } from '../pages/MyAssetsPage';

const COMPANY_ID = '00000000-0000-0000-0000-000000000010';
const TYPE_ID = '00000000-0000-0000-0000-000000000031';

type Handler = (path: string, url: URL, method: string) => Response | undefined;

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function assetId(n: number): string {
  return `00000000-0000-0000-0001-${String(n).padStart(12, '0')}`;
}

function asset(n: number, extra: Record<string, unknown> = {}) {
  return {
    id: assetId(n),
    companyId: COMPANY_ID,
    typeId: TYPE_ID,
    typeName: 'Laptop',
    code: `LT-${String(n).padStart(4, '0')}`,
    name: `Laptop Dell ${String(n)}`,
    serial: `SN${String(n)}`,
    value: 15000000,
    purchaseDate: '2026-12-01',
    supplier: null,
    status: 'IN_STOCK',
    holderEmployeeId: null,
    holderName: null,
    holderCode: null,
    locationUnitId: null,
    locationNote: null,
    since: null,
    hasPhoto: false,
    note: null,
    sourceRef: null,
    version: 0,
    ...extra,
  };
}

function me(permissions: string[]): Response {
  return jsonResponse({
    id: 'acc-1',
    email: 'hr@hrm.local',
    systemAdmin: false,
    companies: [{ companyId: COMPANY_ID, permissions }],
    scope: { wholeGroup: false, companies: {} },
  });
}

function requestOf(input: RequestInfo | URL, init?: RequestInit): { url: URL; method: string } {
  if (input instanceof Request) {
    return { url: new URL(input.url), method: init?.method ?? input.method };
  }
  const href = typeof input === 'string' ? input : input.href;
  return { url: new URL(href, window.location.origin), method: init?.method ?? 'GET' };
}

function commonResponse(path: string, permissions: string[]): Response | undefined {
  if (path === '/auth/me') {
    return me(permissions);
  }
  if (path === '/auth/csrf') {
    return new Response(null, { status: 204 });
  }
  if (path === '/companies') {
    return jsonResponse([{ id: COMPANY_ID, code: 'PIG', name: 'Công ty PIG' }]);
  }
  return path.endsWith('/units') ? jsonResponse([]) : undefined;
}

/** Serves the account, its company and the CSRF token, then hands the rest to the test's handler. */
function mockApi(permissions: string[], handler: Handler) {
  return vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
    const { url, method } = requestOf(input, init);
    const path = url.pathname.replace(/^\/api\/v1/, '');
    const response =
      commonResponse(path, permissions) ?? handler(path, url, method) ?? jsonResponse({}, 404);
    return Promise.resolve(response);
  });
}

function renderAt(entry: string, routes: ReactNode) {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <AppProviders queryClient={qc}>
      <MemoryRouter initialEntries={[entry]}>
        <Routes>{routes}</Routes>
      </MemoryRouter>
    </AppProviders>,
  );
}

describe('asset feature', () => {
  beforeEach(() => {
    localStorage.setItem('hrm.workingCompany', COMPANY_ID);
  });

  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it('printsOneLabelPerSelectedAsset', async () => {
    const ids = Array.from({ length: 30 }, (_, i) => assetId(i + 1));
    const fetchMock = mockApi(['ASSETS:VIEW'], (path, url) => {
      if (path === '/assets') {
        const wanted = url.searchParams.getAll('ids');
        const content = wanted.map((id) => asset(Number(id.slice(-12))));
        return jsonResponse({ content, page: 0, size: 30, totalElements: 30, totalPages: 1 });
      }
      return undefined;
    });

    renderAt(paths.assetLabels(ids), <Route path="/assets/labels" element={<AssetLabelsPage />} />);

    const labels = await screen.findAllByTestId('asset-label');
    expect(labels).toHaveLength(30);
    for (const [i, label] of labels.entries()) {
      const n = String(i + 1).padStart(4, '0');
      expect(within(label).getByText(`LT-${n}`)).toBeInTheDocument();
      expect(within(label).getByText(`Laptop Dell ${String(i + 1)}`)).toBeInTheDocument();
      expect(label.querySelector('svg')).not.toBeNull();
    }
    expect(screen.getByText('30 tem · 24 tem mỗi trang A4')).toBeInTheDocument();
    const listCalls = fetchMock.mock.calls.filter(
      ([input]) => requestOf(input).url.pathname === '/api/v1/assets',
    );
    expect(listCalls).toHaveLength(1);
  });

  it('choosesAssetsToPrintFromTheList', async () => {
    mockApi(['ASSETS:VIEW', 'ASSETS:CREATE', 'ASSETS:UPDATE'], (path) => {
      if (path === '/asset-types') {
        return jsonResponse([
          { id: TYPE_ID, companyId: COMPANY_ID, name: 'Laptop', codePrefix: 'LT', active: true },
        ]);
      }
      if (path === '/assets') {
        return jsonResponse({
          content: [asset(1), asset(2)],
          page: 0,
          size: 20,
          totalElements: 2,
          totalPages: 1,
        });
      }
      return undefined;
    });

    renderAt(
      paths.assets,
      <>
        <Route path="/assets" element={<AssetListPage />} />
        <Route path="/assets/labels" element={<AssetLabelsPage />} />
      </>,
    );

    expect(await screen.findByText('LT-0001')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Thêm tài sản' })).toBeInTheDocument();
    // checkbox 0 selects the whole page; 1 and 2 are the two rows
    const [, first, second] = screen.getAllByRole('checkbox');
    if (!first || !second) {
      throw new Error('row checkboxes missing');
    }
    await userEvent.click(first);
    await userEvent.click(second);
    await userEvent.click(screen.getByRole('button', { name: 'In tem (2)' }));
    expect(await screen.findAllByTestId('asset-label')).toHaveLength(2);
  });

  it('rendersAssetDetail', async () => {
    const held = asset(1, {
      status: 'IN_USE',
      holderEmployeeId: '00000000-0000-0000-0000-000000000020',
      holderName: 'Nguyễn Văn X',
      holderCode: 'NV001',
      since: '2026-12-10',
      note: '<p><strong>Kèm sạc</strong></p>',
    });
    mockApi(['ASSETS:VIEW', 'ASSETS:UPDATE'], (path) => {
      if (path === `/assets/${assetId(1)}`) {
        return jsonResponse(held);
      }
      if (path === `/assets/${assetId(1)}/events`) {
        return jsonResponse([
          {
            id: 'ev-1',
            action: 'ASSIGNED',
            status: 'IN_USE',
            holderEmployeeId: held.holderEmployeeId,
            holderName: 'Nguyễn Văn X',
            eventDate: '2026-12-10',
            actorEmail: 'hr@hrm.local',
            createdAt: '2026-12-10T08:00:00Z',
          },
        ]);
      }
      return undefined;
    });

    renderAt(paths.asset(assetId(1)), <Route path="/assets/:id" element={<AssetDetailPage />} />);

    expect(await screen.findByRole('heading', { name: /LT-0001/ })).toBeInTheDocument();
    expect(screen.getAllByText('Đang dùng').length).toBeGreaterThan(0);
    expect(await screen.findByText('hr@hrm.local')).toBeInTheDocument();
    expect(screen.getByText('Giao')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Thu hồi' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Giao / đặt vị trí' })).not.toBeInTheDocument();
    // TASK-062: dates read DD/MM/YYYY and the note keeps its formatting
    expect(screen.getByText('01/12/2026')).toBeInTheDocument();
    expect((await screen.findByText('Kèm sạc', {}, { timeout: 8000 })).tagName).toBe('STRONG');

    // TASK-062 AC2: the edit form uses a date picker, not a raw date input
    await userEvent.click(screen.getByRole('button', { name: 'Sửa' }));
    const dialog = await screen.findByRole('dialog');
    expect(dialog.querySelector('input[type="date"]')).toBeNull();
    expect(within(dialog).getByLabelText(/Ngày mua/)).toHaveValue('01/12/2026');
    expect(await within(dialog).findByRole('textbox', { name: 'Ghi chú' })).toBeInTheDocument();
  }, 20_000);

  it('showsNoAccessOnForbidden', async () => {
    mockApi([], (path) => {
      if (path === `/assets/${assetId(1)}`) {
        return jsonResponse({ status: 403, code: 'COMMON_FORBIDDEN', title: 'Forbidden' }, 403);
      }
      return undefined;
    });

    renderAt(paths.asset(assetId(1)), <Route path="/assets/:id" element={<AssetDetailPage />} />);

    expect(await screen.findByText('Không có quyền xem tài sản này')).toBeInTheDocument();
    expect(screen.queryByText('LT-0001')).not.toBeInTheDocument();
  });

  it('myAssetsIsReadOnly', async () => {
    mockApi([], (path) => {
      if (path === '/assets/mine') {
        return jsonResponse([
          asset(1, { status: 'IN_USE', since: '2026-12-10' }),
          asset(2, { status: 'IN_USE', since: '2026-12-11' }),
        ]);
      }
      return undefined;
    });

    renderAt(paths.myAssets, <Route path="/my-assets" element={<MyAssetsPage />} />);

    expect(await screen.findByText('LT-0001')).toBeInTheDocument();
    expect(screen.getByText('LT-0002')).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.getAllByRole('row')).toHaveLength(3);
    });
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
    expect(screen.queryByRole('link')).not.toBeInTheDocument();
  });
});
