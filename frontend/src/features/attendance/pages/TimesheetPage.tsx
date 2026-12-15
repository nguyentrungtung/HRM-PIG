import { Tabs, Typography } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import { ReducedHoursTab } from '../components/timesheet/ReducedHoursTab';
import { RuleTab } from '../components/timesheet/RuleTab';
import { TimesheetTab } from '../components/timesheet/TimesheetTab';

/** "Bảng công" of the working company (TASK-036 §3 F): the monthly sheet, the rule and reduced hours. */
export function TimesheetPage(): ReactElement | null {
  const { t } = useTranslation();
  const { companyId } = useWorkingCompany();
  const me = useMe();
  if (!companyId) {
    return null;
  }
  const canUpdate = can(me.data, companyId, 'TIMESHEETS:UPDATE');
  const canViewRule = can(me.data, companyId, 'ATTENDANCE:VIEW');
  return (
    <div>
      <Typography.Title level={3} className="mb-4">
        {t('attendance.timesheet.title')}
      </Typography.Title>
      <Tabs
        items={[
          {
            key: 'sheet',
            label: t('attendance.timesheet.tabs.sheet'),
            children: <TimesheetTab companyId={companyId} canUpdate={canUpdate} />,
          },
          ...(canViewRule
            ? [
                {
                  key: 'rule',
                  label: t('attendance.timesheet.tabs.rule'),
                  children: (
                    <RuleTab
                      companyId={companyId}
                      canManage={can(me.data, companyId, 'ATTENDANCE:UPDATE')}
                    />
                  ),
                },
              ]
            : []),
          {
            key: 'reduced',
            label: t('attendance.timesheet.tabs.reduced'),
            children: <ReducedHoursTab companyId={companyId} canUpdate={canUpdate} />,
          },
        ]}
      />
    </div>
  );
}
