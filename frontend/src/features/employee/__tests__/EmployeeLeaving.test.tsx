import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { describe, expect, it } from 'vitest';
import type { Employee, LeavingRequest } from '../api/useEmployees';
import {
  api,
  employeeRecord,
  FIRST_LOAD,
  FLOW_TIMEOUT,
  mswServer,
  renderAt,
  sessionHandlers,
} from './fixtures.spec';

const EMPLOYEE_ID = 'e-1';

interface Backend {
  handlers: HttpHandler[];
  sent: LeavingRequest[];
  cancels: number;
}

function backend(record: Employee): Backend {
  const state: Backend = { handlers: [], sent: [], cancels: 0 };
  state.handlers = [
    ...sessionHandlers(),
    // before /employees/:id, which would match this path too
    http.get(`${api}/employees/custom-fields`, () => HttpResponse.json([])),
    http.get(`${api}/employees/:id`, () => HttpResponse.json(record)),
    http.get(`${api}/employees/:id/assignments`, () => HttpResponse.json([])),
    http.get(`${api}/employees/:id/contracts`, () => HttpResponse.json([])),
    http.put(`${api}/employees/:id/leaving`, async ({ request }) => {
      const body = (await request.json()) as LeavingRequest;
      state.sent.push(body);
      record.leavingOn = body.lastDay;
      record.leavingReason = body.reason;
      return new HttpResponse(null, { status: 204 });
    }),
    http.delete(`${api}/employees/:id/leaving`, () => {
      state.cancels += 1;
      record.leavingOn = null;
      record.leavingReason = null;
      return new HttpResponse(null, { status: 204 });
    }),
  ];
  return state;
}

const server = mswServer();

async function dialogWith(title: string): Promise<HTMLElement> {
  return waitFor(() => {
    const found = screen.getAllByRole('dialog').find((d) => d.textContent.includes(title));
    if (!found) throw new Error(`no dialog showing ${title}`);
    return found;
  });
}

describe('employee leaving', () => {
  it(
    'recordAndCancelLeaving: checks the hire date, shows the leaving date, cancels after confirming',
    async () => {
      const state = backend(employeeRecord({ id: EMPLOYEE_ID }));
      server.use(...state.handlers);
      const user = userEvent.setup();
      renderAt(`/employees/${EMPLOYEE_ID}`);

      await user.click(
        await screen.findByRole('button', { name: 'Ghi nhận nghỉ việc' }, FIRST_LOAD),
      );
      const form = await dialogWith('Nghỉ việc — Nguyễn Văn An');
      // hired 02/01/2024: the day before is refused at the field
      await user.type(within(form).getByLabelText('Ngày làm việc cuối'), '01/01/2024{Enter}');
      await user.type(within(form).getByLabelText('Lý do'), 'Nghỉ theo nguyện vọng');
      await user.click(within(form).getByRole('button', { name: 'Ghi nhận' }));
      expect(
        await within(form).findByText('Ngày làm việc cuối không được trước ngày vào làm'),
      ).toBeInTheDocument();
      expect(state.sent).toHaveLength(0);

      await user.click(within(form).getByRole('button', { name: 'Huỷ' }));
      await waitFor(() => {
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
      });

      await user.click(screen.getByRole('button', { name: 'Ghi nhận nghỉ việc' }));
      const valid = await dialogWith('Nghỉ việc — Nguyễn Văn An');
      await user.type(within(valid).getByLabelText('Ngày làm việc cuối'), '30/04/2026{Enter}');
      await user.type(within(valid).getByLabelText('Lý do'), 'Nghỉ theo nguyện vọng');
      await user.click(within(valid).getByRole('button', { name: 'Ghi nhận' }));

      expect(await screen.findByText('Nghỉ việc sau ngày 30/04/2026')).toBeInTheDocument();
      expect(state.sent).toEqual([{ lastDay: '2026-04-30', reason: 'Nghỉ theo nguyện vọng' }]);

      await user.click(screen.getByRole('button', { name: 'Huỷ nghỉ việc' }));
      const confirm = await dialogWith('Huỷ nghỉ việc của "Nguyễn Văn An"?');
      await user.click(within(confirm).getByRole('button', { name: 'Huỷ nghỉ việc' }));

      expect(await screen.findByText('Đã huỷ nghỉ việc')).toBeInTheDocument();
      expect(state.cancels).toBe(1);
      await waitFor(() => {
        expect(screen.queryByText(/Nghỉ việc sau ngày/)).not.toBeInTheDocument();
      });
    },
    FLOW_TIMEOUT,
  );

  it('recordAndCancelLeaving: after leaving the date shows and nothing can change', async () => {
    const state = backend(
      employeeRecord({
        id: EMPLOYEE_ID,
        status: 'TERMINATED',
        leavingOn: '2026-04-30',
        leavingReason: 'Hết hợp đồng',
      }),
    );
    server.use(...state.handlers);
    renderAt(`/employees/${EMPLOYEE_ID}`);

    expect(
      await screen.findByText('Đã nghỉ việc từ sau ngày 30/04/2026', {}, FIRST_LOAD),
    ).toBeInTheDocument();
    expect(screen.getByText('Hết hợp đồng')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Huỷ nghỉ việc' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Đổi ngày nghỉ việc' })).not.toBeInTheDocument();
  });
});
