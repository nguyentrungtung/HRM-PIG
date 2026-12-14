import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { describe, expect, it } from 'vitest';
import type { CustomField, CustomFieldRequest } from '../api/useCustomFields';
import type { EmployeeRequest } from '../api/useEmployees';
import {
  api,
  choose,
  COMPANY_ID,
  employeeRecord,
  FIRST_LOAD,
  FLOW_TIMEOUT,
  mswServer,
  renderAt,
  sessionHandlers,
  UNIT_ID,
} from './fixtures.spec';

const SIZE_ID = 'f-size';
const PLATE_ID = 'f-plate';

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

const employee = employeeRecord({
  nationalId: '001090000001',
  sensitiveMasked: false,
  version: 3,
  customValues: { [PLATE_ID]: '29A-12345' },
});

interface Sent {
  record?: EmployeeRequest;
  field?: CustomFieldRequest;
}

function backend(sent: Sent, fields: CustomField[]): HttpHandler[] {
  return [
    ...sessionHandlers(),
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

const server = mswServer();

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
      await user.click(within(dialog).getByRole('switch', { name: /Bắt buộc/ }));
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
