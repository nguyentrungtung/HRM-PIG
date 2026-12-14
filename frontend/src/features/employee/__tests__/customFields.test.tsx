import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent, { type UserEvent } from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { CustomField, CustomFieldRequest } from '../api/useCustomFields';
import type { Employee, EmployeeRequest } from '../api/useEmployees';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const UNIT_ID = '0190f0d6-0000-7000-8000-0000000000u1';
const SIZE_ID = 'f-size';
const PLATE_ID = 'f-plate';
const FIRST_LOAD = { timeout: 10_000 };
const FLOW_TIMEOUT = 20_000;

const size: CustomField = {
  id: SIZE_ID,
  companyId: COMPANY_ID,
  name: 'Size áo',
  type: 'SELECT',
  options: ['S', 'M', 'L'],
  required: true,
  position: 1,
  version: 0,
};
const plate: CustomField = {
  id: PLATE_ID,
  companyId: COMPANY_ID,
  name: 'Biển số xe',
  type: 'TEXT',
  options: [],
  required: false,
  position: 2,
  version: 0,
};

const employee: Employee = {
  id: 'e-1',
  code: 'PIG00001',
  companyId: COMPANY_ID,
  unitId: UNIT_ID,
  fullName: 'Nguyễn Văn An',
  dateOfBirth: '1990-05-01',
  gender: 'MALE',
  nationalId: '001090000001',
  phone: '0912345678',
  email: 'an@congty.vn',
  hireDate: '2024-01-02',
  jobTitle: 'Kế toán viên',
  dependents: [],
  education: [],
  status: 'ACTIVE',
  sensitiveMasked: false,
  version: 3,
  customValues: { [PLATE_ID]: '29A-12345' },
};

interface Sent {
  record?: EmployeeRequest;
  field?: CustomFieldRequest;
}

function backend(sent: Sent, fields: CustomField[]): HttpHandler[] {
  return [
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: 'me',
        email: 'hr@congty.vn',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_ID, permissions: ['EMPLOYEES:VIEW', 'EMPLOYEES:UPDATE'] }],
        scope: { wholeGroup: false, companies: {} },
      }),
    ),
    http.get(`${api}/companies`, () =>
      HttpResponse.json([
        {
          id: COMPANY_ID,
          code: 'PIG',
          name: 'Công ty PIG',
          employeeCodePrefix: 'PIG',
          weeklyDaysOff: [6, 7],
          approvalReminderHours: 24,
          version: 0,
        },
      ]),
    ),
    http.get(`${api}/companies/:companyId/units`, () =>
      HttpResponse.json([
        {
          id: UNIT_ID,
          companyId: COMPANY_ID,
          code: 'KT',
          name: 'Kế toán',
          type: 'DEPARTMENT',
          parentId: null,
          version: 0,
        },
      ]),
    ),
    http.get(`${api}/employees/custom-fields`, () => HttpResponse.json(fields)),
    http.post(`${api}/employees/custom-fields`, async ({ request }) => {
      sent.field = (await request.json()) as CustomFieldRequest;
      const created: CustomField = {
        ...sent.field,
        id: 'f-new',
        options: sent.field.options ?? [],
        version: 0,
      };
      fields.push(created);
      return HttpResponse.json(created, { status: 201 });
    }),
    http.get(`${api}/employees/:id`, () => HttpResponse.json(employee)),
    http.put(`${api}/employees/:id`, async ({ request }) => {
      sent.record = (await request.json()) as EmployeeRequest;
      return HttpResponse.json({ id: employee.id, code: employee.code, version: 4 });
    }),
  ];
}

const server = setupServer();
beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  server.resetHandlers();
});
afterAll(() => {
  server.close();
});

function renderAt(path: string): void {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

async function choose(user: UserEvent, label: string, option: string): Promise<void> {
  await user.click(screen.getByRole('combobox', { name: label }));
  const options = await screen.findAllByTitle(option);
  const last = options.at(-1);
  if (!last) {
    throw new Error(`no option ${option}`);
  }
  await user.click(last);
}

function itemOf(label: string): HTMLElement {
  const item = screen.getByLabelText(label).closest('.ant-form-item');
  if (!(item instanceof HTMLElement)) {
    throw new Error(`no form item ${label}`);
  }
  return item;
}

describe('custom fields', () => {
  it(
    'shows company custom fields and checks required ones',
    async () => {
      const sent: Sent = {};
      server.use(...backend(sent, [size, plate]));
      const user = userEvent.setup();
      renderAt('/employees/e-1');

      // US-03 AC2: the read-only record lists "Thông tin khác"
      expect(await screen.findByText('29A-12345', {}, FIRST_LOAD)).toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: 'Sửa' }));

      // the section shows the company's fields, filled with the stored values
      expect(await screen.findByText('Thông tin khác')).toBeInTheDocument();
      expect(screen.getByLabelText('Biển số xe')).toHaveValue('29A-12345');
      // FR-05: unit, title and manager change only through a transfer
      expect(screen.getByRole('combobox', { name: 'Đơn vị' })).toBeDisabled();
      expect(screen.getByLabelText('Chức danh')).toBeDisabled();

      // a required custom field is checked on save
      await user.click(screen.getByRole('button', { name: 'Lưu' }));
      expect(
        await within(itemOf('Size áo')).findByText('Vui lòng nhập thông tin này'),
      ).toBeInTheDocument();
      expect(sent.record).toBeUndefined();

      await choose(user, 'Size áo', 'M');
      await user.click(screen.getByRole('button', { name: 'Lưu' }));
      await waitFor(() => {
        expect(sent.record?.customValues).toEqual({ [SIZE_ID]: 'M', [PLATE_ID]: '29A-12345' });
      });
      expect(sent.record).toMatchObject({ unitId: UNIT_ID, jobTitle: 'Kế toán viên', version: 3 });
    },
    FLOW_TIMEOUT,
  );

  it(
    'adds a select field',
    async () => {
      const sent: Sent = {};
      server.use(...backend(sent, []));
      const user = userEvent.setup();
      renderAt('/employees/custom-fields');

      await user.click(await screen.findByRole('button', { name: /Thêm trường/ }, FIRST_LOAD));
      const dialog = await screen.findByRole('dialog');
      await user.type(within(dialog).getByLabelText('Tên trường'), 'Size áo');
      await choose(user, 'Kiểu', 'Chọn từ danh sách');
      await user.type(
        within(dialog).getByRole('combobox', { name: 'Danh sách chọn' }),
        'S{Enter}M{Enter}',
      );
      await user.click(within(dialog).getByRole('switch', { name: 'Bắt buộc' }));
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      await waitFor(() => {
        expect(sent.field).toEqual({
          companyId: COMPANY_ID,
          name: 'Size áo',
          type: 'SELECT',
          options: ['S', 'M'],
          required: true,
          position: 0,
          version: null,
        });
      });
      // the list shows the new field
      expect(await screen.findByText('S, M')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );
});
