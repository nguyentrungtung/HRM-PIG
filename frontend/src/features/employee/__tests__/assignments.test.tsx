import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { describe, expect, it } from 'vitest';
import type { TransferRequest, WorkAssignment } from '../api/useAssignments';
import {
  api,
  choose,
  employeeRecord,
  FIRST_LOAD,
  FLOW_TIMEOUT,
  mswServer,
  renderAt,
  sessionHandlers,
  unit,
  UNIT_ID,
} from './fixtures.spec';

const SALES = '0190f0d6-0000-7000-8000-0000000000u2';
const employee = employeeRecord();

const first: WorkAssignment = {
  id: 'a-1',
  employeeId: employee.id,
  kind: 'PRIMARY',
  unitId: UNIT_ID,
  unitName: 'Kế toán',
  jobTitle: 'Kế toán viên',
  startDate: '2024-01-02',
  status: 'CURRENT',
  version: 0,
};

function backend(sent: TransferRequest[], history: WorkAssignment[]): HttpHandler[] {
  return [
    ...sessionHandlers(undefined, [
      unit(UNIT_ID, 'KT', 'Kế toán'),
      unit(SALES, 'KD', 'Kinh doanh'),
    ]),
    http.get(`${api}/employees/custom-fields`, () => HttpResponse.json([])),
    http.get(`${api}/employees`, () =>
      HttpResponse.json({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }),
    ),
    http.get(`${api}/employees/:id`, () => HttpResponse.json(employee)),
    http.get(`${api}/employees/:id/assignments`, () => HttpResponse.json(history)),
    http.post(`${api}/employees/:id/transfers`, async ({ request }) => {
      const body = (await request.json()) as TransferRequest;
      sent.push(body);
      const row: WorkAssignment = {
        ...first,
        id: 'a-2',
        unitId: body.unitId,
        unitName: 'Kinh doanh',
        jobTitle: body.jobTitle,
        startDate: body.effectiveDate,
        status: 'PENDING',
      };
      history.push(row);
      return HttpResponse.json(row, { status: 201 });
    }),
  ];
}

const server = mswServer();

describe('work history', () => {
  it(
    'transfers an employee and shows the history',
    async () => {
      const sent: TransferRequest[] = [];
      server.use(...backend(sent, [{ ...first }]));
      const user = userEvent.setup();
      renderAt('/employees/e-1');

      await user.click(await screen.findByRole('tab', { name: 'Quá trình công tác' }, FIRST_LOAD));
      expect(await screen.findByText('Đang giữ')).toBeInTheDocument();

      // FR-05: a transfer starts from the current post and needs an effective date
      await user.click(screen.getByRole('button', { name: 'Điều chuyển' }));
      const dialog = await screen.findByRole('dialog');
      expect(within(dialog).getByLabelText('Chức danh')).toHaveValue('Kế toán viên');
      await user.type(within(dialog).getByLabelText('Ngày hiệu lực'), '01/02/2099{Enter}');
      await choose(user, 'Đơn vị', 'Kinh doanh (KD)');
      await user.clear(within(dialog).getByLabelText('Chức danh'));
      await user.type(within(dialog).getByLabelText('Chức danh'), 'Chuyên viên kinh doanh');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      await waitFor(() => {
        expect(sent[0]).toEqual({
          effectiveDate: '2099-02-01',
          unitId: SALES,
          jobTitle: 'Chuyên viên kinh doanh',
          managerId: null,
        });
      });
      // the future transfer waits for its day and can be cancelled
      expect(await screen.findByText('Chờ hiệu lực')).toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Huỷ điều chuyển' })).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );
});
