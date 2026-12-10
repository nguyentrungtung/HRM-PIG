import { Button, Table, type TableColumnsType } from 'antd';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useCompanies, type Company } from '../api/useOrganization';
import { CompanyDialog } from '../components/CompanyDialog';
import { ErrorAlert } from '../components/ErrorAlert';
import { QueryError } from '../components/QueryError';

function columns(t: TFunction, onEdit: (company: Company) => void): TableColumnsType<Company> {
  return [
    { title: t('organization.companies.code'), dataIndex: 'code' },
    { title: t('organization.companies.name'), dataIndex: 'name' },
    { title: t('organization.companies.prefix'), dataIndex: 'employeeCodePrefix' },
    {
      title: t('organization.companies.daysOff'),
      dataIndex: 'weeklyDaysOff',
      render: (days: number[]) => days.map((d) => t(`organization.days.${String(d)}`)).join(', '),
    },
    { title: t('organization.companies.reminder'), dataIndex: 'approvalReminderHours' },
    {
      title: t('organization.actions'),
      key: 'actions',
      render: (_: unknown, company: Company) => (
        <Button
          size="small"
          onClick={() => {
            onEdit(company);
          }}
        >
          {t('organization.edit')}
        </Button>
      ),
    },
  ];
}

/** Companies of the group (US-01 AC3): list, create, edit. */
export function CompaniesPage(): ReactElement {
  const { t } = useTranslation();
  const companies = useCompanies();
  const [editing, setEditing] = useState<{ company?: Company } | null>(null);
  const [conflict, setConflict] = useState<Error | null>(null);
  return (
    <section>
      <div className="mb-4 flex items-center justify-between">
        <h1 className="text-xl font-semibold">{t('organization.companies.title')}</h1>
        <Button
          type="primary"
          onClick={() => {
            setConflict(null);
            setEditing({});
          }}
        >
          {t('organization.companies.add')}
        </Button>
      </div>
      {companies.isError && <QueryError onRetry={() => void companies.refetch()} />}
      <ErrorAlert error={conflict} />
      <Table<Company>
        rowKey="id"
        loading={companies.isLoading}
        dataSource={companies.data ?? []}
        pagination={false}
        columns={columns(t, (company) => {
          setConflict(null);
          setEditing({ company });
        })}
      />
      {editing && (
        <CompanyDialog
          company={editing.company}
          onClose={() => {
            setEditing(null);
          }}
          onConflict={(error) => {
            setEditing(null);
            setConflict(error);
          }}
        />
      )}
    </section>
  );
}
