import { QueryClient } from '@tanstack/react-query';
import { render, renderHook, waitFor } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { fetchEmployeesPage } from '../../../shared/api/employees';
import { createAppQueryClient } from '../../../shared/api/queryDefaults';
import { EmployeeSelect } from '../../../shared/ui/EmployeeSelect';
import { useRoles } from '../../access';
import { useUnits } from '../../organization';
import { useCompanies } from '../../workspace';
import { useCompanyRolesForAcl, useCompanyUnitsForAcl } from '../api/useLibrary';

const COMPANY_ID = '00000000-0000-0000-0000-000000000010';
const ROOT_UNIT = '00000000-0000-0000-0000-000000000021';
const CHILD_UNIT = '00000000-0000-0000-0000-000000000022';

function jsonResponse(body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status: 200,
    headers: { 'Content-Type': 'application/json' },
  });
}

function requestUrl(input: RequestInfo | URL): string {
  if (typeof input === 'string') {
    return input;
  }
  return input instanceof URL ? input.toString() : input.url;
}

function makeWrapper(queryClient: QueryClient) {
  return function Wrapper({ children }: { children: ReactNode }): ReactElement {
    return <AppProviders queryClient={queryClient}>{children}</AppProviders>;
  };
}

describe('shared reference-data query caches', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('shares units and roles cache between organization, access and document library', async () => {
    let unitCalls = 0;
    let roleCalls = 0;
    let companyCalls = 0;

    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = requestUrl(input);
      if (url.includes(`/companies/${COMPANY_ID}/units`)) {
        unitCalls += 1;
        return Promise.resolve(
          jsonResponse([
            {
              id: ROOT_UNIT,
              companyId: COMPANY_ID,
              parentId: null,
              code: 'KHOI-A',
              name: 'Khối A',
              type: 'DIVISION',
              version: 0,
            },
            {
              id: CHILD_UNIT,
              companyId: COMPANY_ID,
              parentId: ROOT_UNIT,
              code: 'PKT',
              name: 'Phòng KT',
              type: 'DEPARTMENT',
              version: 0,
            },
          ]),
        );
      }
      if (url.includes(`/companies/${COMPANY_ID}/roles`)) {
        roleCalls += 1;
        return Promise.resolve(
          jsonResponse([
            { id: 'r-1', name: 'Nhân viên', scope: 'SELF', viewSensitive: false, permissions: [] },
          ]),
        );
      }
      if (url.endsWith('/companies')) {
        companyCalls += 1;
        return Promise.resolve(jsonResponse([{ id: COMPANY_ID, code: 'PIG', name: 'PIG' }]));
      }
      if (url.includes('/employees')) {
        return Promise.resolve(
          jsonResponse({
            content: [{ id: 'e-1', code: 'NV01', fullName: 'Nguyễn Văn A' }],
            page: 0,
            size: 20,
            totalElements: 1,
            totalPages: 1,
          }),
        );
      }
      return Promise.resolve(jsonResponse([]));
    });

    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });
    const wrapper = makeWrapper(queryClient);

    // 1. Prime canonical organization / access / workspace hooks
    const orgHook = renderHook(() => useUnits(COMPANY_ID), { wrapper });
    const roleHook = renderHook(() => useRoles(COMPANY_ID), { wrapper });
    const companyHook = renderHook(() => useCompanies(), { wrapper });

    await waitFor(() => {
      expect(orgHook.result.current.isSuccess).toBe(true);
      expect(roleHook.result.current.isSuccess).toBe(true);
      expect(companyHook.result.current.isSuccess).toBe(true);
    });

    expect(unitCalls).toBe(1);
    expect(roleCalls).toBe(1);
    expect(companyCalls).toBe(1);

    // 2. Document library ACL hooks read from the exact same cached entries without refetching
    const aclUnits = renderHook(() => useCompanyUnitsForAcl(COMPANY_ID, true), { wrapper });
    const aclRoles = renderHook(() => useCompanyRolesForAcl(COMPANY_ID, true), { wrapper });

    await waitFor(() => {
      expect(aclUnits.result.current.data).toEqual([
        { id: ROOT_UNIT, name: 'Khối A' },
        { id: CHILD_UNIT, name: 'Khối A / Phòng KT' },
      ]);
      expect(aclRoles.result.current.data).toEqual([{ id: 'r-1', name: 'Nhân viên' }]);
    });

    // Remounting useCompanies also stays fresh within REFERENCE_STALE_TIME (5 minutes)
    companyHook.unmount();
    const companyHookAgain = renderHook(() => useCompanies(), { wrapper });
    await waitFor(() => {
      expect(companyHookAgain.result.current.data).toHaveLength(1);
    });

    expect(unitCalls).toBe(1);
    expect(roleCalls).toBe(1);
    expect(companyCalls).toBe(1);

    // 3. Shared employee fetcher trims query and returns typed page
    const page = await fetchEmployeesPage({
      companyId: COMPANY_ID,
      status: 'ACTIVE',
      q: '  NV01  ',
      page: 0,
      size: 20,
    });
    expect(page.content).toHaveLength(1);
  });

  it('flattens nested unit children in useCompanyUnitsForAcl', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      jsonResponse([
        {
          id: ROOT_UNIT,
          name: 'Khối A',
          children: [{ id: CHILD_UNIT, name: 'Phòng KT', children: [] }],
        },
      ]),
    );
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const { result } = renderHook(() => useCompanyUnitsForAcl(COMPANY_ID, true), {
      wrapper: makeWrapper(queryClient),
    });

    await waitFor(() => {
      expect(result.current.data).toEqual([
        { id: ROOT_UNIT, name: 'Khối A' },
        { id: CHILD_UNIT, name: 'Khối A / Phòng KT' },
      ]);
    });
  });

  it('EmployeeSelect does not cache empty array on failed /employees fetch and recovers on retry', async () => {
    let attempts = 0;
    vi.spyOn(globalThis, 'fetch').mockImplementation(() => {
      attempts += 1;
      if (attempts === 1) {
        return Promise.resolve(
          new Response(JSON.stringify({ code: 'INTERNAL_ERROR' }), {
            status: 503,
            headers: { 'Content-Type': 'application/json' },
          }),
        );
      }
      return Promise.resolve(
        jsonResponse({
          content: [{ id: 'e-1', code: 'NV01', fullName: 'Nguyễn Văn A' }],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1,
        }),
      );
    });

    const queryClient = createAppQueryClient();
    const wrapper = makeWrapper(queryClient);
    const view = render(<EmployeeSelect companyId={COMPANY_ID} />, { wrapper });

    await waitFor(() => {
      expect(attempts).toBe(2);
    });

    const cached = queryClient.getQueryData<{ id: string }[]>(['employee', 'pick', COMPANY_ID, '']);
    expect(cached).toEqual([{ id: 'e-1', code: 'NV01', fullName: 'Nguyễn Văn A' }]);
    view.unmount();
  });
});
