import { Alert, Skeleton } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { errorKey, isNotLinked } from '../api/errors';
import { useMyEmployee } from '../api/useEmployees';
import { EmployeeDetails } from '../components/EmployeeDetails';

/** "Hồ sơ của tôi" (US-05): the caller's own record, read-only; corrections go through HR. */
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
      <EmployeeDetails employee={mine.data} />
    </section>
  );
}
