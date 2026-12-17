import { QueryClient } from '@tanstack/react-query';
import { render, renderHook, screen, waitFor } from '@testing-library/react';
import { type ReactElement, type ReactNode } from 'react';
import { MemoryRouter } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { CurrentAccount } from '../../features/identity';
import { identityKeys } from '../../features/identity/api/useAuth';
import { companiesKey, useWorkingCompany, type Company } from '../../features/workspace';
import { HomePage, setReportingLoaderForTest } from '../HomePage';
import { AppProviders } from '../providers';

const PIG: Company = {
  id: '00000000-0000-0000-0000-000000000001',
  code: 'PIG',
  name: 'Công ty PIG',
  employeeCodePrefix: 'PIG',
  weeklyDaysOff: [7],
  approvalReminderHours: 24,
  version: 0,
};

function makeAccount(permissions: string[], systemAdmin = false): CurrentAccount {
  return {
    id: 'acc-1',
    email: 'user@hrm.local',
    systemAdmin,
    companies: [{ companyId: PIG.id, permissions }],
    scope: { wholeGroup: false, companies: {} },
  };
}

function makeWrapper(queryClient: QueryClient) {
  return function Wrapper({ children }: { children: ReactNode }): ReactElement {
    return (
      <AppProviders queryClient={queryClient}>
        <MemoryRouter>{children}</MemoryRouter>
      </AppProviders>
    );
  };
}

describe('frontend performance safeguards', () => {
  afterEach(() => {
    setReportingLoaderForTest(undefined);
    window.localStorage.clear();
    vi.restoreAllMocks();
  });

  it('useWorkingCompany preserves referential stability across re-renders', () => {
    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false, staleTime: Infinity } },
    });
    queryClient.setQueryData(identityKeys.me(), makeAccount(['EMPLOYEES:VIEW']));
    queryClient.setQueryData(companiesKey, [PIG]);

    const { result, rerender } = renderHook(() => useWorkingCompany(), {
      wrapper: makeWrapper(queryClient),
    });

    const first = result.current;
    rerender();
    const second = result.current;

    expect(second).toBe(first);
    expect(second.companies).toBe(first.companies);
    expect(second.setCompanyId).toBe(first.setCompanyId);
  });

  it('HomePage prefetches reporting chunk only when caller has REPORTS:VIEW', async () => {
    const prefetchSpy = vi.fn().mockResolvedValue({
      HrDashboardPage: (): ReactElement => <div>Mock HR Dashboard</div>,
    });
    setReportingLoaderForTest(prefetchSpy);

    // 1. Regular employee without REPORTS:VIEW: never prefetches reporting chunk
    const empClient = new QueryClient({
      defaultOptions: { queries: { retry: false, staleTime: Infinity } },
    });
    empClient.setQueryData(identityKeys.me(), makeAccount(['EMPLOYEES:VIEW']));
    empClient.setQueryData(companiesKey, [PIG]);

    const empView = render(<HomePage />, { wrapper: makeWrapper(empClient) });
    expect(await screen.findByText('Trang chủ')).toBeInTheDocument();
    expect(prefetchSpy).not.toHaveBeenCalled();
    empView.unmount();

    // 2. HR user with REPORTS:VIEW while /companies is still pending: prefetches immediately
    const hrClient = new QueryClient({
      defaultOptions: { queries: { retry: false, staleTime: Infinity } },
    });
    hrClient.setQueryData(identityKeys.me(), makeAccount(['REPORTS:VIEW']));
    vi.spyOn(globalThis, 'fetch').mockImplementation(
      () =>
        new Promise<Response>(() => {
          // keep /companies pending to verify prefetch starts before companies resolves
        }),
    );

    render(<HomePage />, { wrapper: makeWrapper(hrClient) });
    await waitFor(() => {
      expect(prefetchSpy).toHaveBeenCalledTimes(1);
    });
  });

  it('shell entrypoints expose only lightweight shell symbols without lazy pages', async () => {
    const notificationShell = (await import('../../features/notification/shell')) as Record<
      string,
      unknown
    >;
    const identityShell = (await import('../../features/identity/shell')) as Record<
      string,
      unknown
    >;
    const identityIndex = (await import('../../features/identity')) as Record<string, unknown>;

    expect(Object.keys(notificationShell).sort()).toEqual(['NotificationBell']);
    expect(notificationShell).not.toHaveProperty('NotificationsPage');
    expect(notificationShell).not.toHaveProperty('AnnouncementsPage');
    expect(notificationShell).not.toHaveProperty('AnnouncementDetailPage');

    expect(Object.keys(identityShell).sort()).toEqual([
      'AccountMenu',
      'ActivatePage',
      'LoginPage',
      'RequireAuth',
      'can',
      'useMe',
    ]);
    expect(identityShell).not.toHaveProperty('SecurityPage');
    expect(identityIndex).not.toHaveProperty('SecurityPage');
  });
});
