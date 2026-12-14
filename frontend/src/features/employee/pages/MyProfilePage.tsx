import { Alert, Skeleton, Tabs } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { errorKey, isNotLinked } from '../api/errors';
import { useMyEmployee } from '../api/useEmployees';
import { AssignmentsTab } from '../components/AssignmentsTab';
import { ContractsTab } from '../components/ContractsTab';
import { EmployeeDetails } from '../components/EmployeeDetails';

/** "Hồ sơ của tôi" (US-05, FR-06): own record, work history and contracts, read-only; corrections go through HR. */
export function MyProfilePage(): ReactElement {
  const { t } = useTranslation();
  const mine = useMyEmployee();
  if (mine.error) {
    return (
      <Alert
        type={isNotLinked(mine.error) ? 'info' : 'error'}
        showIcon
        title={t(errorKey(mine.error))}
      />
    );
  }
  if (!mine.data) {
    return <Skeleton active />;
  }
  return (
    <section>
      <h1 className="mb-2 text-xl font-semibold">{t('employee.mine.title')}</h1>
      <p className="mb-4 text-sm text-text-muted">{t('employee.mine.contactHr')}</p>
      <Tabs
        items={[
          {
            key: 'profile',
            label: t('document.tabs.profile'),
            children: <EmployeeDetails employee={mine.data} mine />,
          },
          {
            key: 'history',
            label: t('employee.assignments.tab'),
            children: <AssignmentsTab employee={mine.data} canEdit={false} mine />,
          },
          {
            key: 'contracts',
            label: t('employee.contracts.tab'),
            children: (
              <ContractsTab employeeId={mine.data.id} canEdit={false} canViewDocs={false} mine />
            ),
          },
        ]}
      />
    </section>
  );
}
