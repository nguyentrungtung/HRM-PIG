import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Select } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { employeeBaseKey, fetchEmployeesPage } from '../api/employees';
import { REFERENCE_STALE_TIME } from '../api/queryDefaults';

const PAGE = 20;

interface EmployeeSelectProps {
  /** Only working employees of this company are offered. */
  companyId: string | undefined;
  value?: string | null;
  onChange?: (value: string | null) => void;
  /** Name of the current value, shown before the search loads it (e.g. `managerName`, `headName`). */
  selectedName?: string | null;
  /** An employee who may not be chosen (e.g. the record itself as its own manager). */
  excludeId?: string;
  id?: string;
  placeholder?: string;
  disabled?: boolean;
}

/**
 * Picks one working employee of a company by name or code (TASK-026). Searches on the server, so it works for
 * companies of any size; clearing it sends `null`. Used as an Ant Design form control.
 */
export function EmployeeSelect({
  companyId,
  value,
  onChange,
  selectedName,
  excludeId,
  id,
  placeholder,
  disabled,
}: EmployeeSelectProps): ReactElement {
  const { t } = useTranslation();
  const [search, setSearch] = useState('');
  const q = search.trim();
  const found = useQuery({
    queryKey: [...employeeBaseKey, 'pick', companyId, q] as const,
    enabled: companyId !== undefined,
    staleTime: REFERENCE_STALE_TIME,
    placeholderData: keepPreviousData,
    queryFn: async () => {
      try {
        const data = await fetchEmployeesPage({
          companyId,
          status: 'ACTIVE',
          q,
          page: 0,
          size: PAGE,
        });
        return data.content;
      } catch {
        return [];
      }
    },
  });
  const options = (found.data ?? [])
    .filter((e) => e.id !== excludeId)
    .map((e) => ({ value: e.id, label: `${e.fullName} (${e.code})` }));
  if (value && selectedName && !options.some((o) => o.value === value)) {
    options.unshift({ value, label: selectedName });
  }
  return (
    <Select
      id={id}
      disabled={disabled}
      allowClear
      showSearch={{ filterOption: false, onSearch: setSearch }}
      loading={found.isFetching}
      placeholder={placeholder ?? t('common.employeeSelect.placeholder')}
      notFoundContent={t('common.employeeSelect.empty')}
      value={value ?? undefined}
      options={options}
      onChange={(next: string | undefined) => {
        onChange?.(next ?? null);
      }}
    />
  );
}
