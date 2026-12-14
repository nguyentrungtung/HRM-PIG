import { QueryClient } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { MAX_DOCUMENT_BYTES } from '../api/useDocuments';
import { DocumentLibraryPage } from '../pages/DocumentLibraryPage';

const COMPANY_ID = '00000000-0000-0000-0000-000000000010';
const FOLDER_ID = '00000000-0000-0000-0000-000000000041';
const DOC_ID = '00000000-0000-0000-0000-000000000051';
const FIRST_LOAD = { timeout: 10_000 };
const FLOW_TIMEOUT = 20_000;

interface MockState {
  version: number;
  trashed: boolean;
  restoredFromTrash: boolean;
  purged: boolean;
  folderCreated: boolean;
  permissionsSaved: boolean;
}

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

function docDto(state: MockState, extra?: Record<string, unknown>) {
  return {
    id: DOC_ID,
    companyId: COMPANY_ID,
    folderId: FOLDER_ID,
    folderName: 'Quy chế',
    name: 'quy-che.pdf',
    currentVersion: state.version,
    contentType: 'application/pdf',
    sizeBytes: 2048,
    previewable: true,
    uploadedAt: '2026-12-12T10:00:00Z',
    ...extra,
  };
}

function handleMetaFetch(url: string): Response | null {
  if (url.includes('/auth/me')) {
    return jsonResponse({
      accountId: 'acc-1',
      email: 'hr@hrm.local',
      systemAdmin: false,
      companies: [
        {
          companyId: COMPANY_ID,
          permissions: [
            'DOCUMENTS:VIEW',
            'DOCUMENTS:CREATE',
            'DOCUMENTS:UPDATE',
            'DOCUMENTS:DELETE',
          ],
        },
      ],
      permissions: ['DOCUMENTS:VIEW', 'DOCUMENTS:CREATE', 'DOCUMENTS:UPDATE', 'DOCUMENTS:DELETE'],
    });
  }
  if (url.includes('/auth/csrf')) {
    return new Response(null, { status: 204 });
  }
  if (url.endsWith('/companies')) {
    return jsonResponse([{ id: COMPANY_ID, code: 'C1', name: 'Công ty 1' }]);
  }
  if (url.endsWith(`/document-folders?companyId=${COMPANY_ID}`)) {
    return jsonResponse([
      {
        id: FOLDER_ID,
        companyId: COMPANY_ID,
        parentId: null,
        name: 'Quy chế',
        inheritParent: false,
        effectivePermission: 'MANAGE',
        children: [],
      },
    ]);
  }
  if (url.endsWith('/document-folders')) {
    return null;
  }
  if (url.includes(`/companies/${COMPANY_ID}/roles`)) {
    return jsonResponse([{ id: 'r-1', name: 'Nhân viên' }]);
  }
  if (url.includes(`/companies/${COMPANY_ID}/units`)) {
    return jsonResponse([{ id: 'u-1', name: 'Phòng KT', children: [] }]);
  }
  return null;
}

function handleDocFetch(url: string, method: string, state: MockState): Response | null {
  if (url.includes(`/document-folders/${FOLDER_ID}/permissions`)) {
    if (method === 'PUT') {
      state.permissionsSaved = true;
    }
    return jsonResponse({
      folderId: FOLDER_ID,
      inheritParent: false,
      entries: [{ targetType: 'ALL_COMPANY', targetId: null, permission: 'VIEW' }],
    });
  }
  if (url.includes(`/document-folders/${FOLDER_ID}/documents`)) {
    if (method === 'POST') {
      state.version = 3;
      return jsonResponse(docDto(state), 201);
    }
    return jsonResponse(state.trashed ? [] : [docDto(state)]);
  }
  if (url.includes(`/library-documents/${DOC_ID}/versions/1/restore`) && method === 'POST') {
    state.version = 3;
    return jsonResponse(docDto(state));
  }
  if (url.includes(`/library-documents/${DOC_ID}/versions`)) {
    return jsonResponse([
      {
        id: 'v-2',
        documentId: DOC_ID,
        versionNumber: 2,
        originalName: 'quy-che.pdf',
        contentType: 'application/pdf',
        sizeBytes: 2048,
        previewable: true,
        uploadedBy: 'acc-1',
        uploadedAt: '2026-12-12T11:00:00Z',
      },
      {
        id: 'v-1',
        documentId: DOC_ID,
        versionNumber: 1,
        originalName: 'quy-che.pdf',
        contentType: 'application/pdf',
        sizeBytes: 1024,
        previewable: true,
        uploadedBy: 'acc-1',
        uploadedAt: '2026-12-12T10:00:00Z',
      },
    ]);
  }
  return null;
}

function handleTrashAndFolderFetch(url: string, method: string, state: MockState): Response | null {
  if (url.includes(`/library-documents/${DOC_ID}/download-url`)) {
    return jsonResponse({
      url: `/api/v1/library-documents/${DOC_ID}/content`,
      presigned: false,
      previewable: true,
      contentType: 'application/pdf',
      filename: 'quy-che.pdf',
    });
  }
  if (url.includes('/library-documents/search')) {
    return jsonResponse(state.trashed ? [] : [docDto(state)]);
  }
  if (url.includes(`/library-documents/${DOC_ID}/permanent`) && method === 'DELETE') {
    state.purged = true;
    return new Response(null, { status: 204 });
  }
  if (url.endsWith('/document-folders') && method === 'POST') {
    state.folderCreated = true;
    return jsonResponse(
      {
        id: '00000000-0000-0000-0000-000000000042',
        companyId: COMPANY_ID,
        parentId: FOLDER_ID,
        name: 'Biểu mẫu mới',
        inheritParent: true,
        effectivePermission: 'MANAGE',
        children: [],
      },
      201,
    );
  }
  return null;
}

function handleLibraryFetch(url: string, method: string, state: MockState): Response {
  const meta = handleMetaFetch(url);
  if (meta) {
    return meta;
  }
  const doc = handleDocFetch(url, method, state) ?? handleTrashAndFolderFetch(url, method, state);
  if (doc) {
    return doc;
  }
  if (url.includes(`/library-documents/${DOC_ID}/restore`) && method === 'POST') {
    state.trashed = false;
    state.restoredFromTrash = true;
    return jsonResponse(docDto(state));
  }
  if (url.endsWith(`/library-documents/${DOC_ID}`) && method === 'DELETE') {
    state.trashed = true;
    return new Response(null, { status: 204 });
  }
  if (url.includes('/library-documents/trash')) {
    return jsonResponse(
      state.trashed ? [docDto(state, { deletedAt: '2026-12-12T12:00:00Z' })] : [],
    );
  }
  return jsonResponse({});
}

describe('company document library', () => {
  beforeEach(() => {
    localStorage.setItem('hrm.workingCompany', COMPANY_ID);
  });

  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it(
    'manages library folders, permissions, versions, and trash',
    async () => {
      const user = userEvent.setup();
      const state: MockState = {
        version: 2,
        trashed: false,
        restoredFromTrash: false,
        purged: false,
        folderCreated: false,
        permissionsSaved: false,
      };

      vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
        return Promise.resolve(
          handleLibraryFetch(requestUrl(input), requestMethod(input, init), state),
        );
      });

      renderWithProviders(<DocumentLibraryPage />);
      expect(await screen.findByText('quy-che.pdf', {}, FIRST_LOAD)).toBeInTheDocument();

      // Client-side > 200MB block
      const input = screen.getByTestId('library-file-input');
      const oversized = new File(['x'], 'big.pdf', { type: 'application/pdf' });
      Object.defineProperty(oversized, 'size', { value: MAX_DOCUMENT_BYTES + 1 });
      fireEvent.change(input, { target: { files: [oversized] } });
      expect(await screen.findByText('File vượt quá giới hạn 200 MB')).toBeInTheDocument();

      // Open Permissions modal & save
      await user.click(screen.getByRole('button', { name: /Phân quyền/i }));
      const permDialog = await screen.findByRole('dialog');
      await user.click(within(permDialog).getByRole('button', { name: /Lưu/i }));
      await waitFor(() => {
        expect(state.permissionsSaved).toBe(true);
      });

      // Open Version history & restore v1
      await user.click(screen.getByRole('button', { name: /Lịch sử phiên bản/i }));
      const verDialog = await screen.findByRole('dialog');
      expect(await within(verDialog).findByText('v1')).toBeInTheDocument();
      await user.click(within(verDialog).getByRole('button', { name: /Khôi phục/i }));
      const confirmDialogs = await screen.findAllByRole('dialog');
      const confirmDialog = confirmDialogs[confirmDialogs.length - 1] ?? document.body;
      await user.click(within(confirmDialog).getByRole('button', { name: /Khôi phục/i }));
      await waitFor(() => {
        expect(state.version).toBe(3);
      });
      await user.click(within(verDialog).getByRole('button', { name: /Đóng|Close/i }));

      // Preview PDF & search
      await user.click(within(screen.getByRole('table')).getByRole('button', { name: /Xem/i }));
      expect(await screen.findByTitle('quy-che.pdf')).toBeInTheDocument();
      await user.keyboard('{Escape}');

      // Create subfolder via FolderModal
      await user.click(screen.getByRole('button', { name: /Thêm thư mục/i }));
      const folderDialog = await screen.findByRole('dialog');
      await user.type(within(folderDialog).getByLabelText(/Tên thư mục/i), 'Biểu mẫu mới');
      await user.click(within(folderDialog).getByRole('button', { name: /Lưu/i }));
      await waitFor(() => {
        expect(state.folderCreated).toBe(true);
      });

      // Move to trash & restore, then trash again & purge permanently
      await user.click(within(screen.getByRole('table')).getByRole('button', { name: /Xoá/i }));
      const trashConfirm = await screen.findByRole('dialog');
      await user.click(within(trashConfirm).getByRole('button', { name: /Xoá/i }));
      await waitFor(() => {
        expect(state.trashed).toBe(true);
      });

      await user.click(screen.getByRole('button', { name: /Thùng rác/i }));
      expect(await screen.findByText('quy-che.pdf')).toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: /Xoá vĩnh viễn/i }));
      const purgeConfirm = await screen.findByRole('dialog');
      await user.click(within(purgeConfirm).getByRole('button', { name: /Xoá vĩnh viễn/i }));
      await waitFor(() => {
        expect(state.purged).toBe(true);
      });
    },
    FLOW_TIMEOUT,
  );
});
