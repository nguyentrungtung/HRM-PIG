import type { Dayjs } from 'dayjs';
import { useState } from 'react';
import { toIsoDate } from '../../../shared/ui/dates';
import type { AuditAction, AuditEntityType, AuditLogFilters } from './useReporting';

export interface AuditLogFilterState {
  effectiveCompanyId: string | undefined;
  employeeId: string | undefined;
  entityType: AuditEntityType | undefined;
  action: AuditAction | undefined;
  systemOnly: boolean;
  dateRange: [Dayjs | null, Dayjs | null] | null;
  page: number;
  size: number;
  filters: AuditLogFilters;
  setPage: (page: number) => void;
  setSize: (size: number) => void;
  onCompanyChange: (val: string | undefined) => void;
  onEmployeeChange: (val: string | undefined) => void;
  onEntityTypeChange: (val: AuditEntityType | undefined) => void;
  onActionChange: (val: AuditAction | undefined) => void;
  onDateRangeChange: (next: [Dayjs | null, Dayjs | null] | null) => void;
  onSystemOnlyChange: (checked: boolean) => void;
}

export function useAuditLogState(
  isWholeGroup: boolean,
  workingCompanyId: string | undefined,
): AuditLogFilterState {
  const [selectedCompanyId, setSelectedCompanyId] = useState<string | undefined>(undefined);
  const [employeeId, setEmployeeId] = useState<string | undefined>(undefined);
  const [entityType, setEntityType] = useState<AuditEntityType | undefined>(undefined);
  const [action, setAction] = useState<AuditAction | undefined>(undefined);
  const [systemOnly, setSystemOnly] = useState(false);
  const [dateRange, setDateRange] = useState<[Dayjs | null, Dayjs | null] | null>(null);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);

  const effectiveCompanyId = isWholeGroup
    ? selectedCompanyId
    : (selectedCompanyId ?? workingCompanyId);

  const filters: AuditLogFilters = {
    companyId: effectiveCompanyId,
    employeeId,
    entityType,
    action,
    systemOnly: systemOnly ? true : undefined,
    from: toIsoDate(dateRange?.[0]),
    to: toIsoDate(dateRange?.[1]),
    page,
    size,
  };

  function resetPage<T>(setter: (val: T) => void) {
    return (val: T) => {
      setter(val);
      setPage(0);
    };
  }

  return {
    effectiveCompanyId,
    employeeId,
    entityType,
    action,
    systemOnly,
    dateRange,
    page,
    size,
    filters,
    setPage,
    setSize,
    onCompanyChange: (val: string | undefined) => {
      setSelectedCompanyId(val);
      setEmployeeId(undefined);
      setPage(0);
    },
    onEmployeeChange: resetPage(setEmployeeId),
    onEntityTypeChange: resetPage(setEntityType),
    onActionChange: resetPage(setAction),
    onDateRangeChange: resetPage(setDateRange),
    onSystemOnlyChange: resetPage(setSystemOnly),
  };
}
