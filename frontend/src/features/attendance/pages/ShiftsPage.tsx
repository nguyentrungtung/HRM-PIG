import { Tabs, Typography } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import { AssignmentsTab } from '../components/AssignmentsTab';
import { ScheduleTab } from '../components/ScheduleTab';
import { ShiftsTab } from '../components/ShiftsTab';

/** Shifts, weekly days off, holidays and shift assignments of the working company (US-19). */
export function ShiftsPage(): ReactElement | null {
  const { t } = useTranslation();
  const { companyId } = useWorkingCompany();
  const me = useMe();
  if (!companyId) {
    return null;
  }
  const canManage = can(me.data, companyId, 'ATTENDANCE:UPDATE');
  return (
    <div>
      <Typography.Title level={3} className="mb-4">
        {t('attendance.title')}
      </Typography.Title>
      <Tabs
        items={[
          {
            key: 'shifts',
            label: t('attendance.tabs.shifts'),
            children: <ShiftsTab companyId={companyId} canManage={canManage} />,
          },
          {
            key: 'schedule',
            label: t('attendance.tabs.schedule'),
            children: <ScheduleTab companyId={companyId} canManage={canManage} />,
          },
          {
            key: 'assignments',
            label: t('attendance.tabs.assignments'),
            children: <AssignmentsTab companyId={companyId} canManage={canManage} />,
          },
        ]}
      />
    </div>
  );
}
