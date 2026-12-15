import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { describe, expect, it } from 'vitest';
import type { Contract, ContractRequest } from '../api/useContracts';
import {
  api,
  COMPANY_ID,
  employeeRecord,
  FIRST_LOAD,
  FLOW_TIMEOUT,
  mswServer,
  renderAt,
  sessionHandlers,
} from './fixtures.spec';

const EMPLOYEE_ID = 'e-1';
const employee = employeeRecord({ unitId: 'u-1' });

const expiring: Contract = {
  id: 'c-1',
  companyId: COMPANY_ID,
  employeeId: EMPLOYEE_ID,
  number: 'HD-01',
  type: 'FIXED_TERM',
  startDate: '2025-07-01',
  endDate: '2026-06-30',
  status: 'EXPIRING',
  version: 0,
};

function backend(sent: ContractRequest[]): HttpHandler[] {
  return [
    ...sessionHandlers(),
    // before /employees/:id, which would match this path too
    http.get(`${api}/employees/custom-fields`, () => HttpResponse.json([])),
    http.get(`${api}/employees/me`, () => HttpResponse.json(employee)),
    http.get(`${api}/employees/me/contracts`, () => HttpResponse.json([expiring])),
    http.get(`${api}/employees/:id`, () => HttpResponse.json(employee)),
    http.get(`${api}/employees/:id/contracts`, () => HttpResponse.json([expiring])),
    http.post(`${api}/employees/:id/contracts`, async ({ request }) => {
      sent.push((await request.json()) as ContractRequest);
      return HttpResponse.json(
        {
          type: 'about:blank',
          title: 'Error',
          status: 409,
          code: 'EMPLOYEE_CONTRACT_OVERLAP',
        },
        { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
      );
    }),
  ];
}

const server = mswServer();

describe('contracts', () => {
  it(
    'validates the end date and shows the status',
    async () => {
      const sent: ContractRequest[] = [];
      server.use(...backend(sent));
      const user = userEvent.setup();
      renderAt(`/employees/${EMPLOYEE_ID}`);

      await user.click(await screen.findByRole('tab', { name: 'Hợp đồng' }, FIRST_LOAD));
      // AC4: the list labels the contract "Sắp hết hạn"
      expect(await screen.findByText('Sắp hết hạn')).toBeInTheDocument();
      expect(screen.getByText('HD-01')).toBeInTheDocument();

      // AC6: a fixed-term contract without an end date is refused at the end-date field
      await user.click(screen.getByRole('button', { name: /Thêm hợp đồng/ }));
      const dialog = await screen.findByRole('dialog');
      await user.type(within(dialog).getByLabelText('Số hợp đồng'), 'HD-02');
      // TASK-065 AC5: start and end are one range picker; the end may be left for now
      await user.type(within(dialog).getByLabelText('Thời hạn hợp đồng'), '15/06/2026{Enter}');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));
      expect(
        await within(dialog).findByText(
          'Hợp đồng thử việc / xác định thời hạn cần ngày kết thúc sau ngày bắt đầu',
        ),
      ).toBeInTheDocument();
      expect(sent).toHaveLength(0);

      // TASK-062 AC3: an end that is not after the start is refused on the form
      const end = within(dialog).getByPlaceholderText('Đến ngày');
      await user.click(end);
      await user.type(end, '15/06/2026{Enter}');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));
      expect(
        await within(dialog).findByText('Ngày kết thúc phải sau ngày bắt đầu'),
      ).toBeInTheDocument();
      expect(sent).toHaveLength(0);

      // TASK-062 AC5: the note is formatted text
      await user.click(await within(dialog).findByRole('textbox', { name: 'Ghi chú' }));
      await user.keyboard('Có thử việc');

      // AC5: an overlapping contract is refused by the server
      await user.tripleClick(end);
      await user.keyboard('14/06/2027{Enter}');
      // changing one end of a full range reopens the other: a click outside closes the calendar
      await user.click(within(dialog).getByText('Thêm hợp đồng lao động'));
      expect(end).toHaveValue('14/06/2027');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));
      expect(
        await screen.findByText('Nhân viên đã có hợp đồng hiệu lực trùng khoảng ngày này'),
      ).toBeInTheDocument();
      expect(sent[0]).toMatchObject({
        number: 'HD-02',
        type: 'FIXED_TERM',
        startDate: '2026-06-15',
        endDate: '2027-06-14',
        note: '<p>Có thử việc</p>',
      });
    },
    FLOW_TIMEOUT,
  );

  it(
    'sends an indefinite contract without an end date (TASK-065 AC5)',
    async () => {
      const sent: ContractRequest[] = [];
      server.use(...backend(sent));
      const user = userEvent.setup();
      renderAt(`/employees/${EMPLOYEE_ID}`);

      await user.click(await screen.findByRole('tab', { name: 'Hợp đồng' }, FIRST_LOAD));
      await user.click(await screen.findByRole('button', { name: /Thêm hợp đồng/ }));
      const dialog = await screen.findByRole('dialog');
      await user.type(within(dialog).getByLabelText('Số hợp đồng'), 'HD-03');
      await user.click(within(dialog).getByRole('combobox', { name: /Loại/ }));
      await user.click((await screen.findAllByTitle('Không xác định thời hạn')).at(-1) as Element);
      expect(within(dialog).getByPlaceholderText('Đến ngày')).toBeDisabled();
      await user.type(within(dialog).getByLabelText('Thời hạn hợp đồng'), '01/07/2026{Enter}');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      await waitFor(() => {
        expect(sent[0]).toMatchObject({
          number: 'HD-03',
          type: 'INDEFINITE',
          startDate: '2026-07-01',
          endDate: null,
        });
      });
    },
    FLOW_TIMEOUT,
  );

  it(
    'clears the end date when the contract becomes indefinite (TASK-066 AC1)',
    async () => {
      const sent: ContractRequest[] = [];
      server.use(...backend(sent));
      const user = userEvent.setup();
      renderAt(`/employees/${EMPLOYEE_ID}`);

      await user.click(await screen.findByRole('tab', { name: 'Hợp đồng' }, FIRST_LOAD));
      await user.click(await screen.findByRole('button', { name: /Thêm hợp đồng/ }));
      const dialog = await screen.findByRole('dialog');
      await user.type(within(dialog).getByLabelText('Số hợp đồng'), 'HD-04');
      const start = within(dialog).getByLabelText('Thời hạn hợp đồng');
      await user.type(start, '01/07/2026{Enter}');
      const end = within(dialog).getByPlaceholderText('Đến ngày');
      await user.type(end, '30/06/2027{Enter}');
      await user.click(within(dialog).getByText('Thêm hợp đồng lao động'));
      expect(end).toHaveValue('30/06/2027');

      await user.click(within(dialog).getByRole('combobox', { name: /Loại/ }));
      await user.click((await screen.findAllByTitle('Không xác định thời hạn')).at(-1) as Element);
      expect(end).toBeDisabled();
      expect(end).toHaveValue('');
      expect(start).toHaveValue('01/07/2026');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      await waitFor(() => {
        expect(sent[0]).toMatchObject({
          number: 'HD-04',
          type: 'INDEFINITE',
          startDate: '2026-07-01',
          endDate: null,
        });
      });
    },
    FLOW_TIMEOUT,
  );

  it(
    'shows my own contracts read-only',
    async () => {
      server.use(...backend([]));
      const user = userEvent.setup();
      renderAt('/me');

      // FR-06: "Hồ sơ của tôi" lists my contracts without edit actions
      await user.click(await screen.findByRole('tab', { name: 'Hợp đồng' }, FIRST_LOAD));
      expect(await screen.findByText('HD-01')).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: /Thêm hợp đồng/ })).not.toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Sửa hợp đồng' })).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );
});
