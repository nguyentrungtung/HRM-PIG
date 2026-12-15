import {
  DownloadOutlined,
  HistoryOutlined,
  LockOutlined,
  ReloadOutlined,
  UnlockOutlined,
} from '@ant-design/icons';
import { Alert, Button, Checkbox, DatePicker, Empty, Space, Spin, Tag, Typography } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../../shared/ui/useNotify';
import {
  exportUrl,
  isNotComputed,
  useRecompute,
  useTimesheet,
  type Timesheet,
} from '../../api/useTimesheet';
import { ErrorAlert } from '../ErrorAlert';
import { CloseModal, ReopenModal } from './CloseModals';
import { DayModal } from './DayModal';
import { SymbolLegend } from './SymbolLegend';
import { TimesheetGrid } from './TimesheetGrid';
import { VersionsDrawer } from './VersionsDrawer';

type Dialog = 'close' | 'reopen' | 'versions' | null;

interface MonthProps {
  companyId: string;
  month: string;
  /** e.g. 11/2026 */
  label: string;
}

/** Status tag of a month: "Tạm tính" for a draft (AC19), "Đã chốt" once closed. */
export function StatusTag({ status }: { status: Timesheet['status'] }): ReactElement {
  const { t } = useTranslation();
  const color = { CLOSED: 'green', PREVIEW: 'purple', DRAFT: 'gold' }[status];
  return <Tag color={color}>{t(`attendance.timesheet.status.${status}`)}</Tag>;
}

/** A month picker defaulting to last month, the one HR usually closes. */
export function MonthPicker({
  value,
  onChange,
}: {
  value: Dayjs;
  onChange: (value: Dayjs) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <DatePicker
      picker="month"
      format="MM/YYYY"
      allowClear={false}
      aria-label={t('attendance.timesheet.month')}
      value={value}
      onChange={(picked) => {
        if (picked) {
          onChange(picked);
        }
      }}
    />
  );
}

function stamp(value: string | null | undefined): string {
  return value ? dayjs(value).format('DD/MM/YYYY HH:mm') : '';
}

function Header({ sheet }: { sheet: Timesheet }): ReactElement {
  const { t } = useTranslation();
  return (
    <Space wrap className="mb-3">
      <StatusTag status={sheet.status} />
      {sheet.computedAt && (
        <Typography.Text type="secondary">
          {t('attendance.timesheet.computed', {
            at: stamp(sheet.computedAt),
            by: sheet.computedByName ?? '',
          })}
        </Typography.Text>
      )}
      {sheet.closedAt && (
        <Typography.Text type="secondary">
          {t('attendance.timesheet.closed', {
            at: stamp(sheet.closedAt),
            by: sheet.closedByName ?? '',
          })}
        </Typography.Text>
      )}
    </Space>
  );
}

/** Compute, close and reopen: HR only, each when the month's state allows it. */
function HrActions({
  companyId,
  month,
  label,
  status,
  onDialog,
}: MonthProps & {
  status: Timesheet['status'] | 'NONE';
  onDialog: (d: Dialog) => void;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const recompute = useRecompute();
  const recomputed = (): void => {
    notify.success('attendance.timesheet.done.recomputed', { month: label });
  };
  const run = (): void => {
    if (!recompute.isPending) {
      recompute.mutate({ companyId, month }, { onSuccess: recomputed });
    }
  };
  return (
    <>
      {status !== 'CLOSED' && (
        <Button icon={<ReloadOutlined />} loading={recompute.isPending} onClick={run}>
          {t('attendance.timesheet.recompute')}
        </Button>
      )}
      {status === 'DRAFT' && (
        <Button
          type="primary"
          icon={<LockOutlined />}
          onClick={() => {
            onDialog('close');
          }}
        >
          {t('attendance.timesheet.closeAction')}
        </Button>
      )}
      {status === 'CLOSED' && (
        <Button
          danger
          icon={<UnlockOutlined />}
          onClick={() => {
            onDialog('reopen');
          }}
        >
          {t('attendance.timesheet.reopenAction')}
        </Button>
      )}
      {recompute.error && (
        <div className="basis-full">
          <ErrorAlert error={recompute.error} />
        </div>
      )}
    </>
  );
}

/** Versions, Excel export and the "missing data" filter, for anyone who sees the month. */
function ViewActions({
  companyId,
  month,
  sheet,
  missingOnly,
  onMissingOnly,
  onDialog,
}: Omit<MonthProps, 'label'> & {
  sheet: Timesheet;
  missingOnly: boolean;
  onMissingOnly: (value: boolean) => void;
  onDialog: (d: Dialog) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      {sheet.versions > 0 && (
        <Button
          icon={<HistoryOutlined />}
          onClick={() => {
            onDialog('versions');
          }}
        >
          {t('attendance.timesheet.versionsAction', { count: sheet.versions })}
        </Button>
      )}
      <a href={exportUrl(companyId, month)} download>
        <Button icon={<DownloadOutlined />}>{t('attendance.timesheet.export')}</Button>
      </a>
      <Checkbox
        checked={missingOnly}
        onChange={(event) => {
          onMissingOnly(event.target.checked);
        }}
      >
        {t('attendance.timesheet.missingOnly')}
      </Checkbox>
    </>
  );
}

function MonthDialogs({
  dialog,
  onClose,
  ...month
}: MonthProps & { dialog: Dialog; onClose: () => void }): ReactElement | null {
  if (dialog === 'close') {
    return <CloseModal {...month} onClose={onClose} />;
  }
  if (dialog === 'reopen') {
    return <ReopenModal {...month} onClose={onClose} />;
  }
  if (dialog === 'versions') {
    return <VersionsDrawer {...month} onClose={onClose} />;
  }
  return null;
}

/** The grid of a computed month with its header, legend and the day dialog. */
function SheetBody({
  companyId,
  month,
  sheet,
  missingOnly,
  canUpdate,
}: Omit<MonthProps, 'label'> & {
  sheet: Timesheet;
  missingOnly: boolean;
  canUpdate: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const [opened, setOpened] = useState<{ employeeId: string; date: string } | null>(null);
  const row = sheet.rows.find((r) => r.employeeId === opened?.employeeId);
  const day = row?.days.find((d) => d.date === opened?.date);
  return (
    <>
      <Header sheet={sheet} />
      {sheet.status === 'CLOSED' && (
        <Alert className="mb-3" type="info" showIcon title={t('attendance.timesheet.closedHint')} />
      )}
      <TimesheetGrid
        sheet={sheet}
        missingOnly={missingOnly}
        onDay={(r, d) => {
          setOpened({ employeeId: r.employeeId, date: d.date });
        }}
      />
      <SymbolLegend legend={sheet.legend} />
      {row && day && (
        <DayModal
          key={`${row.employeeId}-${day.date}`}
          companyId={companyId}
          month={month}
          row={row}
          day={day}
          legend={sheet.legend}
          editable={canUpdate && sheet.status === 'DRAFT'}
          onClose={() => {
            setOpened(null);
          }}
        />
      )}
    </>
  );
}

/** Loading, an error, or "not computed yet" for a month without data. */
function MonthState({
  error,
  loading,
  canUpdate,
  label,
}: {
  error: Error | null;
  loading: boolean;
  canUpdate: boolean;
  label: string;
}): ReactElement | null {
  const { t } = useTranslation();
  if (loading) {
    return <Spin />;
  }
  if (isNotComputed(error)) {
    const key = canUpdate ? 'notComputedHr' : 'notComputed';
    return <Empty description={t(`attendance.timesheet.${key}`, { month: label })} />;
  }
  return <ErrorAlert error={error} />;
}

/**
 * The monthly timesheet of the working company (TASK-036 §3 F): compute it, look at each employee's days, set a day
 * by hand, tick "Áp dụng phép", close and reopen it, see its versions and export it to Excel.
 */
export function TimesheetTab({
  companyId,
  canUpdate,
}: {
  companyId: string;
  canUpdate: boolean;
}): ReactElement {
  const [picked, setPicked] = useState<Dayjs>(() => dayjs().subtract(1, 'month'));
  const [missingOnly, setMissingOnly] = useState(false);
  const [dialog, setDialog] = useState<Dialog>(null);
  const month = { companyId, month: picked.format('YYYY-MM'), label: picked.format('MM/YYYY') };
  const sheet = useTimesheet(companyId, month.month);
  const notComputed = isNotComputed(sheet.error);
  const showHr = canUpdate && (notComputed || sheet.data !== undefined);

  return (
    <div>
      <div className="mb-4 flex flex-wrap items-center gap-3">
        <MonthPicker value={picked} onChange={setPicked} />
        {showHr && (
          <HrActions {...month} status={sheet.data?.status ?? 'NONE'} onDialog={setDialog} />
        )}
        {sheet.data && (
          <ViewActions
            {...month}
            sheet={sheet.data}
            missingOnly={missingOnly}
            onMissingOnly={setMissingOnly}
            onDialog={setDialog}
          />
        )}
      </div>
      <MonthState
        error={sheet.error}
        loading={sheet.isLoading}
        canUpdate={canUpdate}
        label={month.label}
      />
      {sheet.data && (
        <SheetBody {...month} sheet={sheet.data} missingOnly={missingOnly} canUpdate={canUpdate} />
      )}
      <MonthDialogs
        {...month}
        dialog={dialog}
        onClose={() => {
          setDialog(null);
        }}
      />
    </div>
  );
}
