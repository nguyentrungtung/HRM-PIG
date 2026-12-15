import { QueryClient } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { ExcelImportPanel } from '../ExcelImportPanel';

const api = `${window.location.origin}/api/v1`;
const UPLOAD = '/companies/c1/contract-imports';
const server = setupServer(
  http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
);

beforeAll(() => {
  server.listen({ onUnhandledRequest: 'error' });
});
afterEach(() => {
  server.resetHandlers();
});
afterAll(() => {
  server.close();
});

function renderPanel(): void {
  render(
    <AppProviders
      queryClient={new QueryClient({ defaultOptions: { mutations: { retry: false } } })}
    >
      <ExcelImportPanel
        title="Nhập hợp đồng đầu kỳ"
        hint="Mỗi dòng là một hợp đồng"
        templateUrl="/api/v1/contract-import-template"
        uploadPath={UPLOAD}
      />
    </AppProviders>,
  );
}

function xlsx(): File {
  return new File(['x'], 'hop-dong.xlsx', {
    type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  });
}

async function choose(): Promise<void> {
  const input = document.querySelector<HTMLInputElement>('input[type="file"]');
  if (!input) throw new Error('no file input');
  await userEvent.setup().upload(input, xlsx());
}

describe('ExcelImportPanel', () => {
  it('lists the refused rows and builds the error file from them (AC6)', async () => {
    let reported: unknown;
    server.use(
      http.post(`${api}${UPLOAD}`, () =>
        HttpResponse.json(
          {
            status: 422,
            code: 'COMMON_IMPORT_ROWS_INVALID',
            totalRows: 4,
            errors: [{ row: 4, column: 'Mã nhân viên', message: 'Không có nhân viên mã X' }],
          },
          { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
      http.post(`${api}/import-error-reports`, async ({ request }) => {
        reported = await request.json();
        return new HttpResponse(new Uint8Array([1, 2]), { status: 200 });
      }),
    );
    renderPanel();

    await choose();

    expect(await screen.findByText(/1 dòng không hợp lệ, chưa ghi dòng nào/)).toBeInTheDocument();
    expect(screen.getByText('Không có nhân viên mã X')).toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('button', { name: /Tải file lỗi/ }));
    await expect
      .poll(() => reported)
      .toEqual({
        errors: [{ row: 4, column: 'Mã nhân viên', message: 'Không có nhân viên mã X' }],
      });
  });

  it('reports how many rows were written (AC5)', async () => {
    server.use(http.post(`${api}${UPLOAD}`, () => HttpResponse.json({ imported: 200 })));
    renderPanel();

    await choose();

    expect(await screen.findByText('Đã nhập 200 dòng')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Tải file mẫu/ })).toHaveAttribute(
      'href',
      '/api/v1/contract-import-template',
    );
  });

  it('names the missing columns of a wrong file', async () => {
    server.use(
      http.post(`${api}${UPLOAD}`, () =>
        HttpResponse.json(
          { status: 422, code: 'COMMON_IMPORT_FILE_INVALID', missingColumns: ['Năm'] },
          { status: 422 },
        ),
      ),
    );
    renderPanel();

    await choose();

    expect(await screen.findByText('File thiếu cột: Năm')).toBeInTheDocument();
  });
});
