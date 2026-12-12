import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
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
  return render(
    <AppProviders>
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

describe('document feature', () => {
  beforeEach(() => {
    localStorage.setItem('hrm.workingCompany', COMPANY_ID);
  });

  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it('lists documents, blocks >20MB client-side, hides sensitive actions, and previews PDF', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = requestUrl(input);
      if (url.includes('/auth/me')) {
        return Promise.resolve(
          jsonResponse({
            id: 'acc-1',
            email: 'hr@hrm.local',
            systemAdmin: false,
            companies: [
              {
                companyId: COMPANY_ID,
                permissions: ['DOCUMENTS:VIEW', 'DOCUMENTS:CREATE', 'DOCUMENTS:DELETE'],
              },
            ],
            scope: { wholeGroup: false, companies: {} },
          }),
        );
      }
      if (url.includes('/document-types')) {
        return Promise.resolve(
          jsonResponse([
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
          ]),
        );
      }
      if (url.includes(`/employees/${EMPLOYEE_ID}/documents`)) {
        return Promise.resolve(
          jsonResponse([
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
          ]),
        );
      }
      if (url.includes('/documents/doc-1/download-url')) {
        return Promise.resolve(
          jsonResponse({
            url: '/api/v1/documents/doc-1/content',
            presigned: false,
            previewable: true,
            contentType: 'application/pdf',
            filename: 'bang-cap.pdf',
          }),
        );
      }
      return Promise.resolve(jsonResponse({}));
    });

    renderWithProviders(<EmployeeDocumentsTab employeeId={EMPLOYEE_ID} companyId={COMPANY_ID} />);

    expect(await screen.findByText('bang-cap.pdf')).toBeInTheDocument();
    expect(screen.getByText('Dữ liệu nhạy cảm (không có quyền xem)')).toBeInTheDocument();

    const previewButtons = screen.getAllByRole('button', { name: /Xem/i });
    expect(previewButtons).toHaveLength(1);
    fireEvent.click(screen.getByRole('button', { name: /Xem/i }));
    expect(await screen.findByTitle('bang-cap.pdf')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Tải lên/i }));
    const fileInput = screen.getByLabelText<HTMLInputElement>('Chọn file');
    const bigFile = new File(['x'], 'too-big.pdf', { type: 'application/pdf' });
    Object.defineProperty(bigFile, 'size', { value: 25 * 1024 * 1024 });
    fireEvent.change(fileInput, { target: { files: [bigFile] } });

    expect(await screen.findByText('File vượt quá giới hạn 20 MB')).toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalledWith(expect.objectContaining({ method: 'POST' }));
  });

  it('shows expiring documents and switches 30/60/90 day filter', async () => {
    const requestedUrls: string[] = [];
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = requestUrl(input);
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
                permissions: ['DOCUMENTS:VIEW', 'DOCUMENTS:UPDATE'],
              },
            ],
            scope: { wholeGroup: false, companies: {} },
          }),
        );
      }
      if (url.endsWith('/companies')) {
        return Promise.resolve(
          jsonResponse([{ id: COMPANY_ID, code: 'C1', name: 'C1', employeeCodePrefix: 'C1' }]),
        );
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
          ]),
        );
      }
      return Promise.resolve(jsonResponse([]));
    });

    renderWithProviders(<ExpiringDocumentsPage />);

    expect(await screen.findByText(/Nguyễn Văn A/)).toBeInTheDocument();
    expect(screen.getByText('29 ngày')).toBeInTheDocument();

    fireEvent.click(screen.getByText('Trong vòng 60 ngày'));
    await waitFor(() => {
      expect(requestedUrls.some((u) => u.includes('days=60'))).toBe(true);
    });
  });
});
