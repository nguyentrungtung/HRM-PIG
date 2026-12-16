import { Alert, Empty, Skeleton } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { errorKey } from '../api/errors';
import { useEmployeeChecklists } from '../api/useOnboarding';
import { ChecklistPanel } from './ChecklistPanel';

export function EmployeeChecklistsTab({ employeeId }: { employeeId: string }): ReactElement {
  const { t } = useTranslation();
  const query = useEmployeeChecklists(employeeId);

  if (query.isPending) return <Skeleton active />;
  if (query.error) return <Alert type="error" showIcon title={t(errorKey(query.error))} />;
  if (!query.data.length) return <Empty description={t('onboarding.checklists.empty')} />;

  return (
    <div>
      {query.data.map((row) => (
        <ChecklistPanel key={row.id} checklist={row} />
      ))}
    </div>
  );
}
