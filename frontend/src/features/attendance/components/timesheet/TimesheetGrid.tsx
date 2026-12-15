import { Table, Tag, Tooltip } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useMemo, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { Timesheet, TimesheetDay, TimesheetRow } from '../../api/useTimesheet';
import { codesBySymbol, TONE_CLASS, toneOf } from './symbols';

const WEEKDAY_KEYS = ['sun', 'mon', 'tue', 'wed', 'thu', 'fri', 'sat'] as const;

type Column = ColumnsType<TimesheetRow>[number];

interface TimesheetGridProps {
  sheet: Timesheet;
  /** Only the employees with a day missing a punch; the other days are dimmed. */
  missingOnly?: boolean;
  /** Opens a day (HR edits it); without it the cells are read-only. */
  onDay?: (row: TimesheetRow, day: TimesheetDay) => void;
  /** Hides the code and name columns (the employee's own timesheet). */
  compact?: boolean;
}

function dayDetails(t: TFunction, day: TimesheetDay): string[] {
  const lines = [
    t('attendance.timesheet.cell.units', { work: day.workUnits, standard: day.standardUnits }),
  ];
  const optional: [boolean, string][] = [
    [day.lateMinutes > 0, t('attendance.timesheet.cell.late', { minutes: day.lateMinutes })],
    [day.earlyMinutes > 0, t('attendance.timesheet.cell.early', { minutes: day.earlyMinutes })],
    [day.overtimeHours > 0, t('attendance.timesheet.cell.overtime', { hours: day.overtimeHours })],
    [day.missingData, t('attendance.timesheet.cell.missing')],
    [day.applyLeave, t('attendance.timesheet.cell.applyLeave')],
  ];
  lines.push(...optional.filter(([shown]) => shown).map(([, line]) => line));
  lines.push(...day.flags.map((flag) => t(`attendance.timesheet.flags.${flag}`)));
  if (day.manual) {
    lines.push(
      t('attendance.timesheet.cell.manual', { by: day.manual.byName, reason: day.manual.reason }),
    );
  }
  return lines;
}

function cellClass(day: TimesheetDay, codes: ReadonlyMap<string, string>, dimmed: boolean): string {
  return [
    'block w-full rounded px-0.5 py-1 text-center text-xs font-medium',
    TONE_CLASS[toneOf(day, codes)],
    day.flags.length > 0 ? 'ring-1 ring-warning' : '',
    dimmed ? 'opacity-30' : '',
  ].join(' ');
}

function DayCell({
  day,
  codes,
  dimmed,
  onOpen,
}: {
  day: TimesheetDay;
  codes: ReadonlyMap<string, string>;
  dimmed: boolean;
  onOpen?: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const marked = day.manual !== null && day.manual !== undefined;
  const label = `${day.date}: ${day.symbol}`;
  const className = cellClass(day, codes, dimmed);
  const content = (
    <span className="relative block">
      {day.symbol}
      {(marked || day.applyLeave) && (
        <span aria-hidden className="absolute -top-1 -right-1 text-[10px] leading-none">
          {marked ? '✎' : '•'}
        </span>
      )}
    </span>
  );
  return (
    <Tooltip
      title={dayDetails(t, day).map((line) => (
        <div key={line}>{line}</div>
      ))}
    >
      {onOpen ? (
        <button
          type="button"
          aria-label={label}
          className={`${className} cursor-pointer border-0`}
          onClick={onOpen}
        >
          {content}
        </button>
      ) : (
        <span aria-label={label} className={className}>
          {content}
        </span>
      )}
    </Tooltip>
  );
}

function numberColumn(title: string, value: (row: TimesheetRow) => number): Column {
  return {
    title,
    key: title,
    width: 84,
    align: 'right',
    render: (_: unknown, row: TimesheetRow) => value(row),
  };
}

function totalColumns(t: TFunction): ColumnsType<TimesheetRow> {
  const label = (key: string): string => t(`attendance.timesheet.totals.${key}`);
  return [
    numberColumn(label('standard'), (r) => r.totals.standardUnits),
    numberColumn(label('work'), (r) => r.totals.workUnits),
    numberColumn(label('paid'), (r) => r.totals.paidUnits),
    numberColumn(label('annual'), (r) => r.totals.absenceUnits.ANNUAL ?? 0),
    numberColumn(label('unpaid'), (r) => r.totals.unpaidUnits),
    numberColumn(label('absent'), (r) => r.totals.absentUnits),
    numberColumn(label('missing'), (r) => r.totals.missingDays),
    numberColumn(label('lateCount'), (r) => r.totals.lateCounts.reduce((a, b) => a + b, 0)),
    numberColumn(label('lateMinutes'), (r) => r.totals.lateMinutes),
    numberColumn(label('earlyMinutes'), (r) => r.totals.earlyMinutes),
    numberColumn(label('overtime'), (r) => r.totals.overtimeHours),
    {
      title: label('insurance'),
      key: 'insurance',
      width: 120,
      render: (_: unknown, row: TimesheetRow) =>
        row.totals.noSocialInsurance ? (
          <Tag color="warning">{t('attendance.timesheet.noSocialInsurance')}</Tag>
        ) : null,
    },
  ];
}

function peopleColumns(t: TFunction): ColumnsType<TimesheetRow> {
  return [
    { title: t('attendance.timesheet.code'), dataIndex: 'employeeCode', fixed: 'left', width: 90 },
    {
      title: t('attendance.timesheet.name'),
      dataIndex: 'fullName',
      fixed: 'left',
      width: 180,
      render: (name: string, row: TimesheetRow) => (
        <div>
          <div>{name}</div>
          {row.unitName && <div className="text-xs text-text-muted">{row.unitName}</div>}
        </div>
      ),
    },
  ];
}

interface DayColumnOptions {
  codes: ReadonlyMap<string, string>;
  missingOnly: boolean;
  onDay?: (row: TimesheetRow, day: TimesheetDay) => void;
}

function dayColumn(t: TFunction, date: string, index: number, options: DayColumnOptions): Column {
  const weekday = WEEKDAY_KEYS[new Date(`${date}T00:00:00`).getDay()] ?? 'sun';
  const { codes, missingOnly, onDay } = options;
  return {
    title: (
      <div className="text-center leading-tight">
        <div>{Number(date.slice(8))}</div>
        <div className="text-[10px] font-normal text-text-muted">
          {t(`attendance.timesheet.weekdays.${weekday}`)}
        </div>
      </div>
    ),
    key: date,
    width: 44,
    align: 'center',
    onCell: () => ({ className: '!p-0.5' }),
    render: (_: unknown, row: TimesheetRow) => {
      const day = row.days[index];
      return day ? (
        <DayCell
          day={day}
          codes={codes}
          dimmed={missingOnly && !day.missingData}
          onOpen={
            onDay
              ? () => {
                  onDay(row, day);
                }
              : undefined
          }
        />
      ) : null;
    },
  };
}

/** The monthly grid: one row per employee, one coloured cell per day, then the month totals (TASK-036 §3 F). */
export function TimesheetGrid({
  sheet,
  missingOnly = false,
  onDay,
  compact = false,
}: TimesheetGridProps): ReactElement {
  const { t } = useTranslation();
  const codes = useMemo(() => codesBySymbol(sheet.legend), [sheet.legend]);
  const rows = missingOnly ? sheet.rows.filter((row) => row.totals.missingDays > 0) : sheet.rows;
  const dates = sheet.rows[0]?.days.map((day) => day.date) ?? [];
  const columns = [
    ...(compact ? [] : peopleColumns(t)),
    ...dates.map((date, index) => dayColumn(t, date, index, { codes, missingOnly, onDay })),
    ...totalColumns(t),
  ];
  return (
    <Table<TimesheetRow>
      rowKey="employeeId"
      size="small"
      bordered
      pagination={rows.length > 50 ? { pageSize: 50, showSizeChanger: false } : false}
      scroll={{ x: 'max-content' }}
      dataSource={rows}
      locale={{ emptyText: t('attendance.timesheet.empty') }}
      columns={columns}
    />
  );
}
