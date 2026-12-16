import { Alert, Button, Input, Select, Table, Tag, TreeSelect, type TableColumnsType } from 'antd';
import dayjs from 'dayjs';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router';
import { can, useMe } from '../../identity';
import { buildTree, useUnits } from '../../organization';
import { useWorkingCompany } from '../../workspace';
import { errorKey } from '../api/errors';
import {
  PAGE_SIZE,
  STATUSES,
  useEmployees,
  type EmployeeListItem,
  type EmployeeQuery,
} from '../api/useEmployees';
import { paths } from '../../../shared/paths';
import { PrivacySettingsModal } from '../components/PrivacySettingsModal';

function columns(t: TFunction): TableColumnsType<EmployeeListItem> {
  return [
    { title: t('employee.fields.code'), dataIndex: 'code' },
    {
      title: t('employee.fields.fullName'),
      dataIndex: 'fullName',
      render: (name: string, row) => <Link to={paths.employee(row.id)}>{name}</Link>,
    },
    { title: t('employee.fields.jobTitle'), dataIndex: 'jobTitle' },
    { title: t('employee.fields.email'), dataIndex: 'email' },
    { title: t('employee.fields.phone'), dataIndex: 'phone' },
    {
      title: t('employee.fields.hireDate'),
      dataIndex: 'hireDate',
      render: (value: string) => dayjs(value).format('DD/MM/YYYY'),
    },
    {
      title: t('employee.fields.leavingOn'),
      dataIndex: 'leavingOn',
      render: (value: string | null | undefined) =>
        value ? dayjs(value).format('DD/MM/YYYY') : '',
    },
    {
      title: t('employee.fields.status'),
      dataIndex: 'status',
      render: (status: EmployeeListItem['status'], row) =>
        row.pseudonymizedAt ? (
          <Tag color="#531dab">{t('employee.statuses.PSEUDONYMIZED')}</Tag>
        ) : (
          <Tag color={status === 'ACTIVE' ? 'green' : 'default'}>
            {t(`employee.statuses.${status}`)}
          </Tag>
        ),
    },
  ];
}

interface FiltersProps {
  query: EmployeeQuery;
  onChange: (next: Partial<EmployeeQuery>) => void;
}

/** Unit (with sub-units) of the working company, status and name / code search. */
function Filters({ query, onChange }: FiltersProps): ReactElement {
  const { t } = useTranslation();
  const units = useUnits(query.companyId);
  return (
    <div className="mb-4 flex flex-wrap gap-2">
      <TreeSelect
        allowClear
        className="min-w-48"
        aria-label={t('employee.fields.unit')}
        placeholder={t('employee.fields.unit')}
        disabled={!query.companyId}
        value={query.unitId}
        treeDefaultExpandAll
        fieldNames={{ value: 'key', label: 'title' }}
        treeData={buildTree(units.data ?? [])}
        onChange={(unitId?: string) => {
          onChange({ unitId });
        }}
      />
      <Select
        allowClear
        className="min-w-36"
        aria-label={t('employee.fields.status')}
        placeholder={t('employee.fields.status')}
        value={query.status}
        options={STATUSES.map((s) => ({ value: s, label: t(`employee.statuses.${s}`) }))}
        onChange={(status?: EmployeeQuery['status']) => {
          onChange({ status });
        }}
      />
      <Input.Search
        allowClear
        className="max-w-64"
        aria-label={t('employee.list.search')}
        placeholder={t('employee.list.search')}
        onSearch={(q) => {
          onChange({ q });
        }}
      />
    </div>
  );
}

const FIRST_PAGE: EmployeeQuery = { page: 0, size: PAGE_SIZE };

function EmployeesHeader({
  companyId,
  onOpenPrivacy,
}: {
  companyId: string | undefined;
  onOpenPrivacy: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const me = useMe();
  return (
    <div className="mb-4 flex items-center justify-between gap-2">
      <h1 className="text-xl font-semibold">{t('employee.list.title')}</h1>
      <div className="flex items-center gap-2">
        {companyId && can(me.data, companyId, 'PRIVACY:UPDATE') && (
          <Button onClick={onOpenPrivacy}>{t('employee.privacy.openButton')}</Button>
        )}
        {can(me.data, companyId, 'EMPLOYEES:CREATE') && (
          <Button type="primary" onClick={() => void navigate(paths.newEmployee)}>
            {t('employee.list.add')}
          </Button>
        )}
      </div>
    </div>
  );
}

/**
 * Employees of the working company in the caller's data scope, paginated on the server (US-02, TASK-017 AC7,
 * TASK-057); another company starts the filters again.
 */
export function EmployeesPage(): ReactElement {
  const { t } = useTranslation();
  const { companyId } = useWorkingCompany();
  const [filters, setFilters] = useState({ companyId, query: FIRST_PAGE });
  const [privacyOpen, setPrivacyOpen] = useState(false);
  if (filters.companyId !== companyId) {
    setFilters({ companyId, query: FIRST_PAGE });
  }
  const query: EmployeeQuery = { ...filters.query, companyId };
  const setQuery = (update: (current: EmployeeQuery) => EmployeeQuery): void => {
    setFilters((current) => ({ ...current, query: update(current.query) }));
  };
  const employees = useEmployees(query);
  return (
    <section>
      <EmployeesHeader
        companyId={companyId}
        onOpenPrivacy={() => {
          setPrivacyOpen(true);
        }}
      />
      {companyId && (
        <PrivacySettingsModal
          companyId={companyId}
          open={privacyOpen}
          onClose={() => {
            setPrivacyOpen(false);
          }}
        />
      )}
      <Filters
        query={query}
        onChange={(next) => {
          setQuery((current) => ({ ...current, ...next, page: 0 }));
        }}
      />
      {employees.error && (
        <Alert className="mb-4" type="error" showIcon title={t(errorKey(employees.error))} />
      )}
      <Table<EmployeeListItem>
        rowKey="id"
        loading={employees.isFetching}
        dataSource={employees.data?.content ?? []}
        columns={columns(t)}
        pagination={{
          current: query.page + 1,
          pageSize: query.size,
          total: employees.data?.totalElements ?? 0,
          showSizeChanger: true,
          pageSizeOptions: [20, 50, 100],
          onChange: (page, size) => {
            setQuery((current) => ({ ...current, page: page - 1, size }));
          },
        }}
      />
    </section>
  );
}
