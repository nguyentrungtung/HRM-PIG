import { useCallback, useMemo, useSyncExternalStore } from 'react';
import { useMe } from '../../identity/shell';
import { useCompanies, type Company } from './companies';

const KEY_PREFIX = 'workspace:company:';
const listeners = new Set<() => void>();

function subscribe(listener: () => void): () => void {
  listeners.add(listener);
  window.addEventListener('storage', listener);
  return () => {
    listeners.delete(listener);
    window.removeEventListener('storage', listener);
  };
}

function storageKey(accountId: string | undefined): string {
  return `${KEY_PREFIX}${accountId ?? ''}`;
}

export interface WorkingCompany {
  /** The company the pages show and the rights are read in; `undefined` while loading or without any company. */
  companyId: string | undefined;
  /** The companies the account may work in: all for the system administrator, else those where it holds a role. */
  companies: Company[];
  /** Picks another company; remembered per account in this browser (AC8). */
  setCompanyId: (companyId: string) => void;
  /** The account and the company list are still loading. */
  isPending: boolean;
}

/**
 * The working company chosen in the header (TASK-057): every company-bound page and the rights shown follow it.
 * A remembered company that is no longer allowed falls back to the first one.
 */
export function useWorkingCompany(): WorkingCompany {
  const me = useMe();
  const all = useCompanies();
  const accountId = me.data?.id;
  const stored = useSyncExternalStore(subscribe, () =>
    window.localStorage.getItem(storageKey(accountId)),
  );
  const companies = useMemo(() => {
    const list = all.data ?? [];
    if (me.data?.systemAdmin) {
      return list;
    }
    return list.filter((company) =>
      me.data?.companies.some((held) => held.companyId === company.id),
    );
  }, [all.data, me.data]);
  const companyId = companies.some((company) => company.id === stored)
    ? (stored ?? undefined)
    : companies[0]?.id;
  const setCompanyId = useCallback(
    (chosen: string) => {
      window.localStorage.setItem(storageKey(accountId), chosen);
      listeners.forEach((listener) => {
        listener();
      });
    },
    [accountId],
  );
  const isPending = me.isPending || all.isPending;
  return useMemo(
    () => ({ companyId, companies, setCompanyId, isPending }),
    [companyId, companies, setCompanyId, isPending],
  );
}
