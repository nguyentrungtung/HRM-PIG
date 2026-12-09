import { http, HttpResponse, type HttpHandler } from 'msw';
import type { Company, Unit, UnitRequest } from '../api/useOrganization';

export const api = `${window.location.origin}/api/v1`;
export const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
export const HANOI_ID = '0190f0d6-0000-7000-8000-0000000000a1';

function problem(status: number, code: string, extra: Record<string, unknown> = {}) {
  return HttpResponse.json(
    { type: 'about:blank', title: 'Error', status, code, ...extra },
    { status, headers: { 'Content-Type': 'application/problem+json' } },
  );
}

export interface OrgBackend {
  handlers: HttpHandler[];
  companies: Company[];
  units: Unit[];
}

/** In-memory organization backend: one company with branch "Hà Nội" (HN). */
export function orgBackend(options: { employeesInUnit?: number } = {}): OrgBackend {
  const companies: Company[] = [
    {
      id: COMPANY_ID,
      code: 'PIG',
      name: 'Công ty PIG',
      employeeCodePrefix: 'PIG',
      weeklyDaysOff: [6, 7],
      approvalReminderHours: 24,
      version: 0,
    },
  ];
  const units: Unit[] = [
    {
      id: HANOI_ID,
      companyId: COMPANY_ID,
      parentId: null,
      code: 'HN',
      name: 'Hà Nội',
      type: 'BRANCH',
      version: 0,
    },
  ];
  let next = 1;
  const handlers = [
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({ id: 'me', email: 'admin@example.com', systemAdmin: true }),
    ),
    http.get(`${api}/companies`, () => HttpResponse.json(companies)),
    http.post(`${api}/companies`, async ({ request }) => {
      const body = (await request.json()) as Omit<Company, 'id' | 'version'>;
      const created = { ...body, id: `company-${String(next++)}`, version: 0 };
      companies.push(created);
      return HttpResponse.json(created, { status: 201 });
    }),
    http.get(`${api}/companies/:companyId/units`, () => HttpResponse.json(units)),
    http.post(`${api}/companies/:companyId/units`, async ({ request }) => {
      const body = (await request.json()) as UnitRequest;
      if (units.some((u) => u.code.toLowerCase() === body.code.toLowerCase())) {
        return problem(409, 'ORG_UNIT_CODE_EXISTS');
      }
      const created: Unit = {
        ...body,
        parentId: body.parentId ?? null,
        id: `unit-${String(next++)}`,
        companyId: COMPANY_ID,
        version: 0,
      };
      units.push(created);
      return HttpResponse.json(created, { status: 201 });
    }),
    http.delete(`${api}/units/:id`, () =>
      options.employeesInUnit
        ? problem(409, 'ORG_UNIT_HAS_EMPLOYEES', { employeeCount: options.employeesInUnit })
        : new HttpResponse(null, { status: 204 }),
    ),
  ];
  return { handlers, companies, units };
}
