import { act, cleanup, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { visibleMenu } from '../../../app/navigation';
import { ApiError } from '../../../shared/api/client';
import { vi as viMessages } from '../../../shared/i18n/vi';
import { paths } from '../../../shared/paths';
import { can, type CurrentAccount } from '../../identity';
import { errorKey as employeeErrorKey } from '../api/errors';
import type { Employee, EmployeeListItem } from '../api/useEmployees';
import {
  api,
  COMPANY_ID,
  employeeRecord,
  FIRST_LOAD,
  FLOW_TIMEOUT,
  mswServer,
  renderAt,
  sessionHandlers,
  UNIT_ID,
} from './fixtures.spec';

const server = mswServer();

const EMPLOYEE_BACKEND_CODES = [
  'EMPLOYEE_NATIONAL_ID_EXISTS',
  'EMPLOYEE_EMAIL_EXISTS',
  'EMPLOYEE_ATTENDANCE_CODE_EXISTS',
  'EMPLOYEE_ACCOUNT_LINKED',
  'EMPLOYEE_INVALID_UNIT',
  'EMPLOYEE_COMPANY_CHANGE',
  'EMPLOYEE_INVALID_MANAGER',
  'EMPLOYEE_CONTRACT_OVERLAP',
  'EMPLOYEE_CONTRACT_NUMBER_EXISTS',
  'EMPLOYEE_CONTRACT_SCAN',
  'EMPLOYEE_CONTRACT_TERMINATION',
  'EMPLOYEE_IMPORT_COLUMNS',
  'EMPLOYEE_IMPORT_FILE',
  'EMPLOYEE_CUSTOM_VALUE',
  'EMPLOYEE_CUSTOM_FIELD_EXISTS',
  'EMPLOYEE_CUSTOM_FIELD',
  'EMPLOYEE_ASSIGNMENT_COMPANY',
  'EMPLOYEE_ASSIGNMENT',
  'EMPLOYEE_TRANSFER_DATE',
  'EMPLOYEE_TRANSFER_PENDING',
  'EMPLOYEE_TRANSFER_REQUIRED',
  'EMPLOYEE_LEAVING_INVALID',
  'EMPLOYEE_LEAVING_NOT_CANCELLABLE',
  'EMPLOYEE_PROFILE_NOT_LINKED',
  'EMPLOYEE_PSEUDONYMIZED',
] as const;

function lookup(key: string): unknown {
  return key
    .split('.')
    .reduce<unknown>(
      (node, part) =>
        node && typeof node === 'object' ? (node as Record<string, unknown>)[part] : undefined,
      viMessages,
    );
}

describe('reidentify & pseudonymization UI (TC-12)', () => {
  afterEach(() => {
    vi.useRealTimers();
  });

  it(
    'showsIdentityForFiveMinutesWithoutExportAndBlocksSysAdmin',
    async () => {
      const sysAdmin: CurrentAccount = {
        id: 'sysadmin-1',
        email: 'sysadmin@congty.vn',
        systemAdmin: true,
        companies: [],
        scope: { wholeGroup: true, companies: {} },
      };
      const dataAdmin: CurrentAccount = {
        id: 'da-1',
        email: 'data-admin@congty.vn',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_ID, permissions: ['PRIVACY:VIEW', 'EMPLOYEES:VIEW'] }],
        scope: { wholeGroup: false, companies: {} },
      };

      expect(can(sysAdmin, COMPANY_ID, 'PRIVACY:VIEW')).toBe(false);
      expect(can(dataAdmin, COMPANY_ID, 'PRIVACY:VIEW')).toBe(true);

      const sysMenuUrls = visibleMenu(sysAdmin, COMPANY_ID).flatMap((entry) =>
        'items' in entry ? entry.items.map((item) => item.to) : [entry.to],
      );
      const daMenuUrls = visibleMenu(dataAdmin, COMPANY_ID).flatMap((entry) =>
        'items' in entry ? entry.items.map((item) => item.to) : [entry.to],
      );
      expect(sysMenuUrls).not.toContain(paths.reidentify);
      expect(daMenuUrls).toContain(paths.reidentify);

      let requestCount = 0;
      server.use(
        ...sessionHandlers(['PRIVACY:VIEW', 'EMPLOYEES:VIEW']),
        http.get(`${api}/companies/:companyId/notifications/unread-count`, () =>
          HttpResponse.json({ count: 0 }),
        ),
        http.get(`${api}/companies/${COMPANY_ID}/privacy-settings`, () =>
          HttpResponse.json({
            companyId: COMPANY_ID,
            pseudonymizeAfterYears: 10,
            version: 0,
          }),
        ),
        http.post(`${api}/employees/reidentify`, () => {
          requestCount += 1;
          return HttpResponse.json({
            employeeId: 'e-psn-1',
            code: 'PIG00099',
            pseudonym: 'PSN-A1B2C3D4E5F6',
            companyId: COMPANY_ID,
            fullName: 'Nguyễn Văn X',
            dateOfBirth: '1988-05-15',
            nationalId: '001203004567',
            phone: '0912345678',
            email: 'x@congty.vn',
            address: '123 Lê Lợi',
            taxCode: '8001234567',
            socialInsuranceNo: '7912345678',
            bankAccount: '1903123456789',
            bankName: 'Techcombank',
            emergencyContact: { name: 'Nguyễn Thị Y', relation: 'Vợ', phone: '0987654321' },
            dependents: [],
            pseudonymizedAt: '2026-03-02T03:00:00Z',
            expiresAt: new Date(Date.now() + 300_000).toISOString(),
            ttlSeconds: 300,
          });
        }),
      );

      vi.useFakeTimers({ shouldAdvanceTime: true });
      const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
      renderAt(paths.reidentify);

      const psnInput = await screen.findByLabelText('Mã bút danh (PSN)', {}, FIRST_LOAD);
      const reasonInput = screen.getByLabelText('Lý do tra cứu');
      const submitBtn = screen.getByRole('button', { name: 'Tra lại danh tính' });

      // Short reason (< 10 chars) must validate client-side without calling backend
      await user.type(psnInput, 'PSN-A1B2C3D4E5F6');
      await user.type(reasonInput, 'ngắn');
      await user.click(submitBtn);
      expect(
        await screen.findByText('Lý do cần ít nhất 10 ký tự (sau khi bỏ khoảng trắng)'),
      ).toBeInTheDocument();
      expect(requestCount).toBe(0);

      // Valid reason submits and reveals decrypted identity with 5-min countdown & no export
      await user.clear(reasonInput);
      await user.type(reasonInput, 'Toà án yêu cầu cung cấp');
      await user.click(submitBtn);

      expect(await screen.findByText('Nguyễn Văn X')).toBeInTheDocument();
      expect(screen.getByText('001203004567')).toBeInTheDocument();
      expect(screen.getByText('0912345678')).toBeInTheDocument();
      expect(screen.getByText(/05:00|04:59/)).toBeInTheDocument();
      expect(requestCount).toBe(1);
      expect(screen.queryByRole('button', { name: /xuất|export|tải/i })).not.toBeInTheDocument();

      // Advance 5 minutes (300s) -> sensitive identity auto-clears from DOM and state
      await act(async () => {
        await vi.advanceTimersByTimeAsync(300_000);
      });

      await waitFor(() => {
        expect(screen.queryByText('Nguyễn Văn X')).not.toBeInTheDocument();
      });
      expect(screen.queryByText('001203004567')).not.toBeInTheDocument();

      // SYSTEM_ADMIN opening ReidentifyPage sees denial banner and no lookup form
      vi.useRealTimers();
      cleanup();
      server.use(
        http.get(`${api}/auth/me`, () =>
          HttpResponse.json({
            id: 'sysadmin-1',
            email: 'sysadmin@congty.vn',
            systemAdmin: true,
            companies: [],
            scope: { wholeGroup: true, companies: {} },
          }),
        ),
      );
      renderAt(paths.reidentify);
      expect(
        await screen.findByText(
          'Quản trị hệ thống không được phép tra lại danh tính',
          {},
          FIRST_LOAD,
        ),
      ).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Tra lại danh tính' })).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'shows pseudonymized status on terminated list/detail and allows retention config without manual trigger',
    async () => {
      const psnRow: EmployeeListItem = {
        id: 'e-psn-2',
        code: 'PIG00088',
        fullName: 'PSN-112233445566',
        companyId: COMPANY_ID,
        unitId: UNIT_ID,
        jobTitle: 'Kế toán',
        email: 'psn-112233445566@pseudonym.local',
        phone: 'PSN-112233445566',
        hireDate: '2015-01-01',
        status: 'TERMINATED',
        leavingOn: '2016-01-01',
        pseudonym: 'PSN-112233445566',
        pseudonymizedAt: '2026-03-02T03:00:00Z',
      };
      const psnDetail: Employee = employeeRecord({
        id: 'e-psn-2',
        code: 'PIG00088',
        fullName: 'PSN-112233445566',
        dateOfBirth: '1900-01-01',
        nationalId: 'PSN-112233445566',
        phone: 'PSN-112233445566',
        email: 'psn-112233445566@pseudonym.local',
        status: 'TERMINATED',
        leavingOn: '2016-01-01',
        sensitiveMasked: false,
        pseudonym: 'PSN-112233445566',
        pseudonymizedAt: '2026-03-02T03:00:00Z',
      });
      let savedYears: number | undefined;
      server.use(
        ...sessionHandlers(['EMPLOYEES:VIEW', 'EMPLOYEES:UPDATE', 'PRIVACY:UPDATE']),
        http.get(`${api}/companies/:companyId/notifications/unread-count`, () =>
          HttpResponse.json({ count: 0 }),
        ),
        http.get(`${api}/employees`, () =>
          HttpResponse.json({
            content: [psnRow],
            page: 0,
            size: 20,
            totalElements: 1,
            totalPages: 1,
          }),
        ),
        http.get(`${api}/employees/e-psn-2`, () => HttpResponse.json(psnDetail)),
        http.get(`${api}/employees/custom-fields`, () => HttpResponse.json([])),
        http.get(`${api}/companies/${COMPANY_ID}/privacy-settings`, () =>
          HttpResponse.json({ companyId: COMPANY_ID, pseudonymizeAfterYears: 10, version: 0 }),
        ),
        http.put(`${api}/companies/${COMPANY_ID}/privacy-settings`, async ({ request }) => {
          const body = (await request.json()) as { pseudonymizeAfterYears: number };
          savedYears = body.pseudonymizeAfterYears;
          return HttpResponse.json({
            companyId: COMPANY_ID,
            pseudonymizeAfterYears: body.pseudonymizeAfterYears,
            version: 1,
          });
        }),
      );

      const user = userEvent.setup();
      renderAt(paths.employees);

      expect(await screen.findByText('Đã bút danh hoá', {}, FIRST_LOAD)).toBeInTheDocument();
      expect(screen.getByRole('link', { name: 'PSN-112233445566' })).toBeInTheDocument();
      // No manual pseudonymization run button anywhere
      expect(
        screen.queryByRole('button', { name: /chạy bút danh|run pseudonym/i }),
      ).not.toBeInTheDocument();

      // Open privacy retention settings modal and save 15 years
      await user.click(screen.getByRole('button', { name: 'Cấu hình lưu trữ' }));
      const dialog = await screen.findByRole('dialog');
      const yearsInput = within(dialog).getByLabelText('Số năm trước khi bút danh hoá');
      await user.clear(yearsInput);
      await user.type(yearsInput, '15');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));
      await waitFor(() => {
        expect(savedYears).toBe(15);
      });

      // Detail page renders "—" for birth date, badge "Đã bút danh hoá", and disables/hides Edit
      cleanup();
      renderAt(paths.employee('e-psn-2'));
      expect(await screen.findByText(/Hồ sơ đã bút danh hoá/, {}, FIRST_LOAD)).toBeInTheDocument();
      expect(screen.queryByText('01/01/1900')).not.toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Sửa' })).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it.each(EMPLOYEE_BACKEND_CODES)(
    'maps employee backend error %s to a Vietnamese message',
    (code) => {
      const key = employeeErrorKey(new ApiError(409, code));
      expect(key).not.toBe('employee.errors.failed');
      expect(typeof lookup(key)).toBe('string');
    },
  );
});
