// Shared test fixtures for the employee feature tests. Named *.spec so tooling treats it as test code;
// vitest only runs *.test files, so it is not a suite itself.
import { QueryClient } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import type { UserEvent } from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { setupServer, type SetupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { Employee } from '../api/useEmployees';

/** Shared set-up of the employee feature tests: one company, an HR account, MSW and the app router. */
export const api = `${window.location.origin}/api/v1`;
export const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
export const UNIT_ID = '0190f0d6-0000-7000-8000-0000000000u1';
// the first render of a file also loads the lazy page chunk and the app frame — slower than the 1 s findBy default on CI
export const FIRST_LOAD = { timeout: 10_000 };
// a whole UI flow (many renders + typing) outruns vitest's 5 s default on the CI runner with coverage
export const FLOW_TIMEOUT = 20_000;

/** A record of the company; masked unless overridden. */
export function employeeRecord(overrides: Partial<Employee> = {}): Employee {
  return {
    id: 'e-1',
    code: 'PIG00001',
    companyId: COMPANY_ID,
    unitId: UNIT_ID,
    fullName: 'Nguyễn Văn An',
    dateOfBirth: '1990-05-01',
    gender: 'MALE',
    nationalId: '********0001',
    phone: '0912345678',
    email: 'an@congty.vn',
    hireDate: '2024-01-02',
    jobTitle: 'Kế toán viên',
    dependents: [],
    education: [],
    status: 'ACTIVE',
    sensitiveMasked: true,
    version: 0,
    customValues: {},
    ...overrides,
  };
}

/** A department of the company. */
export interface TestUnit {
  id: string;
  companyId: string;
  code: string;
  name: string;
  type: string;
  parentId: null;
  version: number;
}

export function unit(id: string, code: string, name: string): TestUnit {
  return { id, companyId: COMPANY_ID, code, name, type: 'DEPARTMENT', parentId: null, version: 0 };
}

/** Session, the signed-in HR account with `permissions` in the company, the company and its `units`. */
export function sessionHandlers(
  permissions: string[] = ['EMPLOYEES:VIEW', 'EMPLOYEES:UPDATE'],
  units = [unit(UNIT_ID, 'KT', 'Kế toán')],
): HttpHandler[] {
  return [
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: 'me',
        email: 'hr@congty.vn',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_ID, permissions }],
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
    http.get(`${api}/companies/:companyId/units`, () => HttpResponse.json(units)),
  ];
}

/** An MSW server started for the test file, reset after each test. */
export function mswServer(): SetupServer {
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
  return server;
}

/** Renders the whole app at `path`. */
export function renderAt(path: string): void {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

/** Picks `option` in the select labelled `label` (the dropdown renders outside the field). */
export async function choose(user: UserEvent, label: string, option: string): Promise<void> {
  await user.click(screen.getByRole('combobox', { name: label }));
  const options = await screen.findAllByTitle(option);
  const last = options.at(-1);
  if (!last) {
    throw new Error(`no option ${option}`);
  }
  await user.click(last);
}
