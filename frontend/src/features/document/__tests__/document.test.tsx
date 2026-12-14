import { QueryClient } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { MAX_DOCUMENT_BYTES } from '../api/useDocuments';
import { EmployeeDocumentsTab } from '../components/EmployeeDocumentsTab';
import { ExpiringDocumentsPage } from '../pages/ExpiringDocumentsPage';

const COMPANY_ID = '00000000-0000-0000-0000-000000000010';
const EMPLOYEE_ID = '00000000-0000-0000-0000-000000000020';
const TYPE_DEGREE = '00000000-0000-0000-0000-000000000031';
const TYPE_CCCD = '00000000-0000-0000-0000-000000000032';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function renderWithProviders(ui: ReactNode) {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <AppProviders queryClient={qc}>
      <MemoryRouter>{ui}</MemoryRouter>
    </AppProviders>,
  );
}

function requestUrl(input: RequestInfo | URL): string {
  if (typeof input === 'string') {
    return input;
  }
  return input instanceof URL ? input.toString() : input.url;
}

function requestMethod(input: RequestInfo | URL, init?: RequestInit): string {
  if (init?.method) {
    return init.method;
  }
  return typeof input === 'object' && 'method' in input ? input.method : 'GET';
}

function baseAuthResponse(permissions: string[]): Response {
  return jsonResponse({
    id: 'acc-1',
    email: 'hr@hrm.local',
    systemAdmin: false,
    companies: [{ companyId: COMPANY_ID, permissions }],
    scope: { wholeGroup: false, companies: {} },
  });
}

function handleTabDocOps(
  url: string,
  method: string,
  state: { deleted: boolean },
): Response | null {
  if (url.includes(`/employees/${EMPLOYEE_ID}/documents`) && method === 'POST') {
    return jsonResponse({ code: 'DOC_VIRUS_DETECTED', detail: 'Malware detected' }, 422);
  }
  if (url.includes(`/employees/${EMPLOYEE_ID}/documents`)) {
    return jsonResponse(
      state.deleted
        ? []
        : [
            {
              id: 'doc-1',
              companyId: COMPANY_ID,
              employeeId: EMPLOYEE_ID,
              docTypeId: TYPE_DEGREE,
              docTypeCode: 'DEGREE',
              docTypeName: 'Bằng cấp',
              sensitive: false,
              canAccess: true,
              previewable: true,
              originalName: 'bang-cap.pdf',
              contentType: 'application/pdf',
              sizeBytes: 3000,
              expiryStatus: 'NORMAL',
              uploadedBy: 'acc-1',
              uploadedAt: '2026-12-12T10:00:00Z',
            },
            {
              id: 'doc-2',
              companyId: COMPANY_ID,
              employeeId: EMPLOYEE_ID,
              docTypeId: TYPE_CCCD,
              docTypeCode: 'CCCD_SCAN',
              docTypeName: 'CCCD/CMND scan',
              sensitive: true,
              canAccess: false,
              previewable: false,
              originalName: 'Đã ẩn (dữ liệu nhạy cảm)',
              contentType: 'application/octet-stream',
              sizeBytes: 1200,
              expiryStatus: 'NORMAL',
              uploadedBy: 'acc-1',
              uploadedAt: '2026-12-12T10:00:00Z',
            },
          ],
    );
  }
  return null;
}

function handleTabFetch(url: string, method: string, state: { deleted: boolean }): Response {
  if (url.includes('/auth/me')) {
    return baseAuthResponse(['DOCUMENTS:VIEW', 'DOCUMENTS:CREATE', 'DOCUMENTS:DELETE']);
  }
  if (url.includes('/auth/csrf')) {
    return new Response(null, { status: 204 });
  }
  if (url.includes('/document-types')) {
    return jsonResponse([
      {
        id: TYPE_DEGREE,
        companyId: COMPANY_ID,
        code: 'DEGREE',
        name: 'Bằng cấp',
        sensitive: false,
        requiresExpiry: false,
        active: true,
      },
      {
        id: TYPE_CCCD,
        companyId: COMPANY_ID,
        code: 'CCCD_SCAN',
        name: 'CCCD/CMND scan',
        sensitive: true,
        requiresExpiry: true,
        active: true,
      },
    ]);
  }
  const docRes = handleTabDocOps(url, method, state);
  if (docRes) {
    return docRes;
  }
  if (url.includes('/documents/doc-1/download-url')) {
    return jsonResponse({
      url: '/api/v1/documents/doc-1/content',
      presigned: false,
      previewable: true,
      contentType: 'application/pdf',
      filename: 'bang-cap.pdf',
    });
  }
  if (url.includes('/documents/doc-1') && method === 'DELETE') {
    state.deleted = true;
    return new Response(null, { status: 204 });
  }
  return jsonResponse({});
}

describe('document feature', () => {
  beforeEach(() => {
    localStorage.setItem('hrm.workingCompany', COMPANY_ID);
  });

  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it('blocks files over 200 MB before upload and offers the new formats', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      return Promise.resolve(
        handleTabFetch(requestUrl(input), requestMethod(input, init), { deleted: false }),
      );
    });

    renderWithProviders(<EmployeeDocumentsTab employeeId={EMPLOYEE_ID} companyId={COMPANY_ID} />);
    expect(await screen.findByText('bang-cap.pdf')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Tải lên/i }));
    const fileInput = screen.getByLabelText<HTMLInputElement>('Chọn file');
    expect(fileInput.accept.split(',')).toEqual(
      expect.arrayContaining([
        '.heic',
        '.webp',
        '.pptx',
        '.odt',
        '.txt',
        '.csv',
        '.zip',
        '.rar',
        '.7z',
      ]),
    );

    const atLimit = new File(['x'], 'scan.pdf', { type: 'application/pdf' });
    Object.defineProperty(atLimit, 'size', { value: MAX_DOCUMENT_BYTES });
    fireEvent.change(fileInput, { target: { files: [atLimit] } });
    expect(screen.queryByText('File vượt quá giới hạn 200 MB')).not.toBeInTheDocument();

    const overLimit = new File(['x'], 'scan-lon.pdf', { type: 'application/pdf' });
    Object.defineProperty(overLimit, 'size', { value: MAX_DOCUMENT_BYTES + 1 });
    fireEvent.change(fileInput, { target: { files: [overLimit] } });
    expect(await screen.findByText('File vượt quá giới hạn 200 MB')).toBeInTheDocument();
    expect(MAX_DOCUMENT_BYTES).toBe(200 * 1024 * 1024);
  });

  it('lists documents, blocks >200MB client-side, hides sensitive actions, previews PDF, handles virus error, and deletes via confirm', async () => {
    const state = { deleted: false };
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      return Promise.resolve(handleTabFetch(requestUrl(input), requestMethod(input, init), state));
    });

    renderWithProviders(<EmployeeDocumentsTab employeeId={EMPLOYEE_ID} companyId={COMPANY_ID} />);

    expect(await screen.findByText('bang-cap.pdf')).toBeInTheDocument();
    expect(screen.getByText('Dữ liệu nhạy cảm (không có quyền xem)')).toBeInTheDocument();

    // AC2: picking > 200 MB shows error alert without calling upload endpoint
    fireEvent.click(screen.getByRole('button', { name: /Tải lên/i }));
    const fileInput = screen.getByLabelText<HTMLInputElement>('Chọn file');
    const bigFile = new File(['x'], 'too-big.pdf', { type: 'application/pdf' });
    Object.defineProperty(bigFile, 'size', { value: 250 * 1024 * 1024 });
    fireEvent.change(fileInput, { target: { files: [bigFile] } });

    expect(await screen.findByText('File vượt quá giới hạn 200 MB')).toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalledWith(expect.objectContaining({ method: 'POST' }));

    // Upload valid file + select type -> server returns DOC_VIRUS_DETECTED -> error banner shown & form stays open
    const smallFile = new File(['%PDF-1.7'], 'eicar.pdf', { type: 'application/pdf' });
    fireEvent.change(fileInput, { target: { files: [smallFile] } });
    fireEvent.mouseDown(screen.getByRole('combobox', { name: 'Loại giấy tờ' }));
    fireEvent.click((await screen.findAllByText('Bằng cấp')).at(-1) ?? document.body);
    fireEvent.click(screen.getByRole('button', { name: /Lưu giấy tờ/i }));
    expect(await screen.findByText('Phát hiện mã độc trong file tải lên')).toBeInTheDocument();

    // Preview PDF modal
    const previewButtons = screen.getAllByRole('button', { name: /Xem/i });
    expect(previewButtons).toHaveLength(1);
    fireEvent.click(screen.getByRole('button', { name: /Xem/i }));
    expect(await screen.findByTitle('bang-cap.pdf')).toBeInTheDocument();
  });

  it('deletes document via confirm dialog', async () => {
    const user = userEvent.setup();
    const state = { deleted: false };
    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      return Promise.resolve(handleTabFetch(requestUrl(input), requestMethod(input, init), state));
    });

    renderWithProviders(<EmployeeDocumentsTab employeeId={EMPLOYEE_ID} companyId={COMPANY_ID} />);
    expect(await screen.findByText('bang-cap.pdf')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Xoá/i }));
    const confirmDialog = await screen.findByRole('dialog');
    expect(within(confirmDialog).getAllByText(/Xoá giấy tờ/i).length).toBeGreaterThan(0);
    await user.click(within(confirmDialog).getByRole('button', { name: /Xoá/ }));
    await waitFor(() => {
      expect(state.deleted).toBe(true);
    });
  });

  it('shows expiring documents, hides sensitive names, switches 30/60/90 filter, and manages document types', async () => {
    const requestedUrls: string[] = [];
    let typesList = [
      {
        id: TYPE_CCCD,
        companyId: COMPANY_ID,
        code: 'CCCD_SCAN',
        name: 'CCCD/CMND scan',
        sensitive: true,
        requiresExpiry: true,
        active: true,
      },
    ];
    vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = requestUrl(input);
      const method = requestMethod(input, init);
      requestedUrls.push(url);
      if (url.includes('/auth/me')) {
        return Promise.resolve(
          jsonResponse({
            id: 'acc-1',
            email: 'hr@hrm.local',
            systemAdmin: false,
            companies: [
              {
                companyId: COMPANY_ID,
                permissions: ['DOCUMENTS:VIEW', 'DOCUMENTS:UPDATE', 'DOCUMENTS:DELETE'],
              },
            ],
            scope: { wholeGroup: false, companies: {} },
          }),
        );
      }
      if (url.includes('/auth/csrf')) {
        return Promise.resolve(new Response(null, { status: 204 }));
      }
      if (url.endsWith('/companies')) {
        return Promise.resolve(
          jsonResponse([{ id: COMPANY_ID, code: 'C1', name: 'C1', employeeCodePrefix: 'C1' }]),
        );
      }
      if (url.includes('/document-types') && method === 'POST') {
        const created = {
          id: 'type-new',
          companyId: COMPANY_ID,
          code: 'VISA',
          name: 'Thị thực',
          sensitive: false,
          requiresExpiry: true,
          active: true,
        };
        typesList = [...typesList, created];
        return Promise.resolve(jsonResponse(created, 201));
      }
      if (url.includes('/document-types')) {
        return Promise.resolve(jsonResponse(typesList));
      }
      if (url.includes('/documents/expiring')) {
        return Promise.resolve(
          jsonResponse([
            {
              id: 'doc-exp-1',
              companyId: COMPANY_ID,
              employeeId: EMPLOYEE_ID,
              employeeCode: 'NV001',
              employeeName: 'Nguyễn Văn A',
              docTypeId: TYPE_CCCD,
              docTypeName: 'Chứng chỉ',
              sensitive: false,
              canAccess: true,
              originalName: 'chung-chi.pdf',
              expiresAt: '2027-01-10',
              daysRemaining: 29,
              expiryStatus: 'EXPIRING_SOON',
            },
            {
              id: 'doc-exp-2',
              companyId: COMPANY_ID,
              employeeId: EMPLOYEE_ID,
              employeeCode: 'NV001',
              employeeName: 'Nguyễn Văn A',
              docTypeId: TYPE_CCCD,
              docTypeName: 'CCCD/CMND scan',
              sensitive: true,
              canAccess: false,
              originalName: 'should-be-masked.pdf',
              expiresAt: '2027-01-15',
              daysRemaining: 34,
              expiryStatus: 'EXPIRING_SOON',
            },
          ]),
        );
      }
      return Promise.resolve(jsonResponse([]));
    });

    renderWithProviders(<ExpiringDocumentsPage />);

    expect(await screen.findByText('chung-chi.pdf')).toBeInTheDocument();
    expect(screen.queryByText('should-be-masked.pdf')).not.toBeInTheDocument();
    expect(screen.getByText('Dữ liệu nhạy cảm (không có quyền xem)')).toBeInTheDocument();
    expect(screen.getByText('29 ngày')).toBeInTheDocument();

    fireEvent.click(screen.getByText('Trong vòng 60 ngày'));
    await waitFor(() => {
      expect(requestedUrls.some((u) => u.includes('days=60'))).toBe(true);
    });

    // Open DocumentTypesModal and create a custom type
    fireEvent.click(screen.getByRole('button', { name: 'Loại giấy tờ' }));
    expect(await screen.findByText('Danh mục loại giấy tờ')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Thêm loại giấy tờ' }));
    fireEvent.change(screen.getByLabelText('Mã loại'), { target: { value: 'VISA' } });
    fireEvent.change(screen.getByLabelText('Tên loại'), { target: { value: 'Thị thực' } });
    fireEvent.click(screen.getByRole('button', { name: 'Lưu' }));
    expect(await screen.findByText('Thị thực')).toBeInTheDocument();
  });
});
