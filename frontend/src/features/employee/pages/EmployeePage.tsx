import { Alert, Button, Empty, Skeleton, Tabs } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate, useParams } from 'react-router';
import { paths } from '../../../shared/paths';
import { useNotify } from '../../../shared/ui/useNotify';
import { EmployeeDocumentsTab } from '../../document';
import { can, useMe } from '../../identity';
import { EmployeeChecklistsTab } from '../../onboarding';
import { EmployeeSalaryTab } from '../../payroll';
import { useWorkingCompany } from '../../workspace';
import { errorKey } from '../api/errors';
import { useEmployee } from '../api/useEmployees';
import { AssignmentsTab } from '../components/AssignmentsTab';
import { ContractsTab } from '../components/ContractsTab';
import { EmployeeDetails } from '../components/EmployeeDetails';
import { EmployeeForm } from '../components/EmployeeForm';
import { LeavingPanel } from '../components/LeavingPanel';

type EmployeeRecord = NonNullable<ReturnType<typeof useEmployee>['data']>;

interface TabParams {
  record: EmployeeRecord;
  canViewDocs: boolean;
  canViewOnboarding: boolean;
  canViewSalary: boolean;
  canEditContracts: boolean;
  labels: {
    profile: string;
    history: string;
    contracts: string;
    documents: string;
    checklists: string;
    salary: string;
  };
}

/** Create a record in the working company (TASK-057); after saving, open it. */
export function NewEmployeePage(): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const navigate = useNavigate();
  const { companyId, isPending } = useWorkingCompany();
  if (isPending) return <Skeleton active />;
  if (!companyId) return <Empty />;
  return (
    <section>
      <h1 className="mb-4 text-xl font-semibold">{t('employee.form.createTitle')}</h1>
      <EmployeeForm
        key={companyId}
        companyId={companyId}
        onSaved={(saved) => {
          notify.success('employee.form.created', { code: saved.code });
          void navigate(paths.employee(saved.id));
        }}
        onCancel={() => void navigate(paths.employees)}
      />
    </section>
  );
}

function buildEmployeeTabs(params: TabParams) {
  const { record, labels } = params;
  const tabs = [
    { key: 'profile', label: labels.profile, children: <EmployeeDetails employee={record} /> },
    {
      key: 'history',
      label: labels.history,
      children: <AssignmentsTab employee={record} canEdit={params.canEditContracts} />,
    },
    {
      key: 'contracts',
      label: labels.contracts,
      children: (
        <ContractsTab
          employeeId={record.id}
          canEdit={params.canEditContracts}
          canViewDocs={params.canViewDocs}
        />
      ),
    },
  ];
  if (params.canViewDocs) {
    tabs.push({
      key: 'documents',
      label: labels.documents,
      children: <EmployeeDocumentsTab employeeId={record.id} companyId={record.companyId} />,
    });
  }
  if (params.canViewOnboarding) {
    tabs.push({
      key: 'checklists',
      label: labels.checklists,
      children: <EmployeeChecklistsTab employeeId={record.id} />,
    });
  }
  if (params.canViewSalary) {
    tabs.push({
      key: 'salary',
      label: labels.salary,
      children: (
        <EmployeeSalaryTab key={record.id} companyId={record.companyId} employeeId={record.id} />
      ),
    });
  }
  return tabs;
}

function EmployeeHeader({
  record,
  showEdit,
  onEdit,
}: {
  record: EmployeeRecord;
  showEdit: boolean;
  onEdit: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex items-center justify-between gap-2">
      <h1 className="text-xl font-semibold">
        {record.fullName} · {record.code}
      </h1>
      {showEdit && (
        <Button type="primary" onClick={onEdit}>
          {t('employee.view.edit')}
        </Button>
      )}
    </div>
  );
}

/** One record (US-02): read-only, then "Edit" for people who may change it and see it in full. */
export function EmployeePage(): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const { id } = useParams();
  const me = useMe();
  const employee = useEmployee(id);
  const [editing, setEditing] = useState(false);

  if (employee.error) return <Alert type="error" showIcon title={t(errorKey(employee.error))} />;
  if (!employee.data) return <Skeleton active />;

  const record = employee.data;
  const canEdit = can(me.data, record.companyId, 'EMPLOYEES:UPDATE');
  const isPseudonymized = Boolean(record.pseudonymizedAt);
  const editable = canEdit && !record.sensitiveMasked && !isPseudonymized;
  const tabs = buildEmployeeTabs({
    record,
    canViewDocs: can(me.data, record.companyId, 'DOCUMENTS:VIEW'),
    canViewOnboarding: can(me.data, record.companyId, 'ONBOARDING:VIEW'),
    canViewSalary:
      can(me.data, record.companyId, 'PAYROLL:VIEW') &&
      can(me.data, record.companyId, 'SENSITIVE:VIEW'),
    canEditContracts: canEdit,
    labels: {
      profile: t('document.tabs.profile'),
      history: t('employee.assignments.tab'),
      contracts: t('employee.contracts.tab'),
      documents: t('document.tabs.documents'),
      checklists: t('onboarding.checklists.tab'),
      salary: t('payroll.salary.tab'),
    },
  });

  return (
    <section>
      <EmployeeHeader
        record={record}
        showEdit={editable && !editing}
        onEdit={() => {
          setEditing(true);
        }}
      />
      {!editing && !isPseudonymized && <LeavingPanel employee={record} canEdit={canEdit} />}
      {editing ? (
        <EmployeeForm
          employee={record}
          onSaved={() => {
            notify.success('employee.form.saved');
            setEditing(false);
          }}
          onCancel={() => {
            setEditing(false);
          }}
        />
      ) : (
        <Tabs items={tabs} />
      )}
    </section>
  );
}
