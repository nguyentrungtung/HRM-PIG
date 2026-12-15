import { Alert, DatePicker, Descriptions, Empty, Space, Spin, Tag, Typography } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { isNotComputed, useMyTimesheet, type TimesheetTotals } from '../api/useTimesheet';
import { ErrorAlert } from '../components/ErrorAlert';
import { SymbolLegend } from '../components/timesheet/SymbolLegend';
import { TimesheetGrid } from '../components/timesheet/TimesheetGrid';
import { StatusTag } from '../components/timesheet/TimesheetTab';

function Totals({ totals }: { totals: TimesheetTotals }): ReactElement {
  const { t } = useTranslation();
  const late = totals.lateCounts.reduce((sum, count) => sum + count, 0);
  return (
    <Descriptions size="small" bordered column={{ xs: 1, sm: 2, lg: 4 }} className="mt-4">
      <Descriptions.Item label={t('attendance.timesheet.totals.standard')}>
        {totals.standardUnits}
      </Descriptions.Item>
      <Descriptions.Item label={t('attendance.timesheet.totals.work')}>
        {totals.workUnits}
      </Descriptions.Item>
      <Descriptions.Item label={t('attendance.timesheet.totals.paid')}>
        {totals.paidUnits}
      </Descriptions.Item>
      <Descriptions.Item label={t('attendance.timesheet.totals.annual')}>
        {totals.absenceUnits.ANNUAL ?? 0}
      </Descriptions.Item>
      <Descriptions.Item label={t('attendance.timesheet.totals.absent')}>
        {totals.absentUnits}
      </Descriptions.Item>
      <Descriptions.Item label={t('attendance.timesheet.totals.missing')}>
        {totals.missingDays}
      </Descriptions.Item>
      <Descriptions.Item label={t('attendance.timesheet.totals.lateCount')}>
        {late}
      </Descriptions.Item>
      <Descriptions.Item label={t('attendance.timesheet.totals.lateMinutes')}>
        {totals.lateMinutes}
      </Descriptions.Item>
      <Descriptions.Item label={t('attendance.timesheet.totals.earlyMinutes')}>
        {totals.earlyMinutes}
      </Descriptions.Item>
      <Descriptions.Item label={t('attendance.timesheet.totals.overtime')}>
        {totals.overtimeHours}
      </Descriptions.Item>
      {totals.noSocialInsurance && (
        <Descriptions.Item label={t('attendance.timesheet.totals.insurance')}>
          <Tag color="warning">{t('attendance.timesheet.noSocialInsurance')}</Tag>
        </Descriptions.Item>
      )}
    </Descriptions>
  );
}

/** "Bảng công của tôi" (AC19): the employee's own line, "Tạm tính" until the month is closed, with the legend. */
export function MyTimesheetPage(): ReactElement {
  const { t } = useTranslation();
  const [picked, setPicked] = useState<Dayjs>(() => dayjs().subtract(1, 'month'));
  const month = picked.format('YYYY-MM');
  const sheet = useMyTimesheet(month);
  const row = sheet.data?.rows[0];

  return (
    <div>
      <Typography.Title level={3} className="mb-4">
        {t('attendance.timesheet.mineTitle')}
      </Typography.Title>
      <Space wrap className="mb-4">
        <DatePicker
          picker="month"
          format="MM/YYYY"
          allowClear={false}
          aria-label={t('attendance.timesheet.month')}
          value={picked}
          onChange={(value) => {
            if (value) {
              setPicked(value);
            }
          }}
        />
        {sheet.data && <StatusTag status={sheet.data.status} />}
      </Space>
      {sheet.isLoading && <Spin />}
      {isNotComputed(sheet.error) ? (
        <Empty
          description={t('attendance.timesheet.notComputed', { month: picked.format('MM/YYYY') })}
        />
      ) : (
        <ErrorAlert error={sheet.error} />
      )}
      {sheet.data && (
        <>
          {sheet.data.status === 'DRAFT' && (
            <Alert
              className="mb-3"
              type="warning"
              showIcon
              title={t('attendance.timesheet.draftHint')}
            />
          )}
          {row ? (
            <>
              <TimesheetGrid sheet={sheet.data} compact />
              <Totals totals={row.totals} />
            </>
          ) : (
            <Empty description={t('attendance.timesheet.noRow')} />
          )}
          <SymbolLegend legend={sheet.data.legend} />
        </>
      )}
    </div>
  );
}
