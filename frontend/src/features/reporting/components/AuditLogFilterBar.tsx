import { Checkbox, DatePicker, Select } from 'antd';
import type { Dayjs } from 'dayjs';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DATE_FORMAT } from '../../../shared/ui/dates';
import { EmployeeSelect } from '../../../shared/ui/EmployeeSelect';
import type { AuditAction, AuditEntityType } from '../api/useReporting';

const ACTIONS: readonly AuditAction[] = [
  'VIEW_SENSITIVE',
  'CREATE',
  'UPDATE',
  'DELETE',
  'VIEW',
  'EXPORT',
];

const ENTITY_TYPES: readonly AuditEntityType[] = [
  'EMPLOYEE',
  'CONTRACT',
  'ASSIGNMENT',
  'DOCUMENT',
  'TIMESHEET',
  'TIMESHEET_DAY',
  'ROLE',
  'ACCOUNT',
  'AUDIT_LOG',
  'HEADCOUNT_REPORT',
];

export interface AuditLogFilterBarProps {
  isWholeGroup: boolean;
  effectiveCompanyId: string | undefined;
  employeeSelectCompanyId: string | undefined;
  companyOptions: { value: string; label: string }[];
  employeeId: string | undefined;
  entityType: AuditEntityType | undefined;
  action: AuditAction | undefined;
  systemOnly: boolean;
  dateRange: [Dayjs | null, Dayjs | null] | null;
  onCompanyChange: (companyId: string | undefined) => void;
  onEmployeeChange: (employeeId: string | undefined) => void;
  onEntityTypeChange: (entityType: AuditEntityType | undefined) => void;
  onActionChange: (action: AuditAction | undefined) => void;
  onDateRangeChange: (next: [Dayjs | null, Dayjs | null] | null) => void;
  onSystemOnlyChange: (checked: boolean) => void;
}

/** Responsive filter bar for audit logs (usable from >= 360px, NFR-05). */
function AuditDateActorFilters(props: AuditLogFilterBarProps): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <div className="sm:col-span-2">
        <DatePicker.RangePicker
          className="w-full"
          format={DATE_FORMAT}
          value={props.dateRange}
          onChange={props.onDateRangeChange}
        />
      </div>
      <div className="flex items-center">
        <Checkbox
          checked={props.systemOnly}
          onChange={(e) => {
            props.onSystemOnlyChange(e.target.checked);
          }}
        >
          {t('reporting.auditLogs.filters.systemOnly')}
        </Checkbox>
      </div>
    </>
  );
}

export function AuditLogFilterBar(props: AuditLogFilterBarProps): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
      <Select
        aria-label={t('reporting.auditLogs.filters.company')}
        placeholder={t('reporting.auditLogs.filters.company')}
        allowClear={props.isWholeGroup}
        value={props.effectiveCompanyId ?? (props.isWholeGroup ? '' : undefined)}
        options={props.companyOptions}
        onChange={(val: string | undefined) => {
          props.onCompanyChange(val === '' ? undefined : val);
        }}
      />
      <EmployeeSelect
        companyId={props.employeeSelectCompanyId}
        value={props.employeeId ?? null}
        placeholder={t('reporting.auditLogs.filters.employee')}
        onChange={(val) => {
          props.onEmployeeChange(val ?? undefined);
        }}
      />
      <Select
        aria-label={t('reporting.auditLogs.filters.entityType')}
        placeholder={t('reporting.auditLogs.filters.entityType')}
        allowClear
        value={props.entityType}
        options={ENTITY_TYPES.map((et) => ({
          value: et,
          label: t(`reporting.auditLogs.entityTypes.${et}`),
        }))}
        onChange={props.onEntityTypeChange}
      />
      <Select
        aria-label={t('reporting.auditLogs.filters.action')}
        placeholder={t('reporting.auditLogs.filters.action')}
        allowClear
        value={props.action}
        options={ACTIONS.map((a) => ({
          value: a,
          label: t(`reporting.auditLogs.actions.${a}`),
        }))}
        onChange={props.onActionChange}
      />
      <AuditDateActorFilters {...props} />
    </div>
  );
}
