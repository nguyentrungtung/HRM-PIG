import { Button, Drawer, Empty, Spin, Table, Typography } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import dayjs from 'dayjs';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import {
  useTimesheetVersion,
  useTimesheetVersions,
  type TimesheetVersion,
} from '../../api/useTimesheet';
import { ErrorAlert } from '../ErrorAlert';
import { SymbolLegend } from './SymbolLegend';
import { TimesheetGrid } from './TimesheetGrid';

function stamp(value: string | null | undefined): string {
  return value ? dayjs(value).format('DD/MM/YYYY HH:mm') : '';
}

function Event({ at, by, note }: { at: string; by: string; note?: string | null }): ReactElement {
  return (
    <div>
      <div>
        {stamp(at)} — {by}
      </div>
      {note && <div className="text-xs text-text-muted">{note}</div>}
    </div>
  );
}

function versionColumns(
  t: TFunction,
  shown: number | undefined,
  onShow: (number: number) => void,
): ColumnsType<TimesheetVersion> {
  return [
    { title: '#', dataIndex: 'number', width: 48 },
    {
      title: t('attendance.timesheet.versions.closed'),
      key: 'closed',
      render: (_: unknown, v: TimesheetVersion) => (
        <Event
          at={v.closedAt}
          by={v.closedByName}
          note={
            v.closeReason
              ? t('attendance.timesheet.versions.forced', { reason: v.closeReason })
              : null
          }
        />
      ),
    },
    {
      title: t('attendance.timesheet.versions.reopened'),
      key: 'reopened',
      render: (_: unknown, v: TimesheetVersion) =>
        v.reopenedAt ? (
          <Event at={v.reopenedAt} by={v.reopenedByName ?? ''} note={v.reopenReason} />
        ) : null,
    },
    {
      key: 'view',
      width: 90,
      render: (_: unknown, v: TimesheetVersion) => (
        <Button
          size="small"
          type={shown === v.number ? 'primary' : 'default'}
          onClick={() => {
            onShow(v.number);
          }}
        >
          {t('attendance.timesheet.versions.view')}
        </Button>
      ),
    },
  ];
}

function VersionSheet({
  companyId,
  month,
  number,
}: {
  companyId: string;
  month: string;
  number: number;
}): ReactElement {
  const { t } = useTranslation();
  const version = useTimesheetVersion(companyId, month, number);
  return (
    <div className="mt-6">
      <Typography.Title level={5}>
        {t('attendance.timesheet.versions.sheet', { number })}
      </Typography.Title>
      <ErrorAlert error={version.error} />
      {version.isLoading && <Spin />}
      {version.data?.sheet && (
        <>
          <TimesheetGrid sheet={version.data.sheet} />
          <SymbolLegend legend={version.data.sheet.legend} />
        </>
      )}
    </div>
  );
}

/** Every closing of the month and the sheet kept at each (AC32). */
export function VersionsDrawer({
  companyId,
  month,
  label,
  onClose,
}: {
  companyId: string;
  month: string;
  label: string;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const versions = useTimesheetVersions(companyId, month, true);
  const [shown, setShown] = useState<number | undefined>();
  return (
    <Drawer
      open
      size="90vw"
      title={t('attendance.timesheet.versions.title', { month: label })}
      onClose={onClose}
    >
      <ErrorAlert error={versions.error} />
      <Table<TimesheetVersion>
        rowKey="number"
        size="small"
        pagination={false}
        loading={versions.isLoading}
        dataSource={versions.data ?? []}
        locale={{ emptyText: <Empty description={t('attendance.timesheet.versions.empty')} /> }}
        columns={versionColumns(t, shown, setShown)}
      />
      {shown !== undefined && <VersionSheet companyId={companyId} month={month} number={shown} />}
    </Drawer>
  );
}
