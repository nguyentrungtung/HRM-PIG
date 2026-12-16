import { Select } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { usePayrollEmployees } from '../api/usePayroll';

interface Props {
  companyId: string | undefined;
  value?: string | null;
  onChange?: (value: string | null) => void;
  id?: string;
  disabled?: boolean;
}

/**
 * Picks an active employee visible to the payroll viewer via `/payroll-employees` so users with
 * `PAYROLL:VIEW` do not require `EMPLOYEES:VIEW`.
 */
export function PayrollEmployeeSelect({
  companyId,
  value,
  onChange,
  id,
  disabled,
}: Props): ReactElement {
  const { t } = useTranslation();
  const [search, setSearch] = useState('');
  const found = usePayrollEmployees(companyId, search.trim());
  const options = (found.data ?? []).map((e) => ({
    value: e.id,
    label: `${e.fullName} (${e.code})`,
  }));

  return (
    <Select
      id={id}
      disabled={disabled}
      allowClear
      showSearch={{ filterOption: false, onSearch: setSearch }}
      loading={found.isFetching}
      placeholder={t('common.employeeSelect.placeholder')}
      notFoundContent={t('common.employeeSelect.empty')}
      value={value ?? undefined}
      options={options}
      onChange={(next: string | undefined) => {
        onChange?.(next ?? null);
      }}
    />
  );
}
