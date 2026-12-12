import { ClockCircleOutlined } from '@ant-design/icons';
import { Alert, Button, Card, DatePicker, Space, Statistic, Table, Tag, Typography } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import dayjs from 'dayjs';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { ApiError } from '../../../shared/api/client';
import { paths } from '../../../shared/paths';
import { useNotify } from '../../../shared/ui/useNotify';
import { errorKey } from '../api/errors';
import {
  useMyAttendanceCalendar,
  useWebPunch,
  type MyAttendanceCalendar,
  type MyAttendanceDay,
  type WebPunchRequest,
} from '../api/useAttendance';
import { ErrorAlert } from '../components/ErrorAlert';

function readBrowserLocation(): Promise<WebPunchRequest> {
  if (typeof navigator === 'undefined' || !('geolocation' in navigator)) {
    return Promise.resolve({});
  }
  return new Promise((resolve) => {
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        resolve({ latitude: pos.coords.latitude, longitude: pos.coords.longitude });
      },
      () => {
        resolve({});
      },
      { timeout: 3000, maximumAge: 60_000 },
    );
  });
}

const VN_TIME = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'Asia/Ho_Chi_Minh',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false,
});

function formatTime(iso: string): string {
  return VN_TIME.format(new Date(iso));
}

function dateCell(value: string, row: MyAttendanceDay, t: TFunction): ReactElement {
  return (
    <Space size={4}>
      <span>{dayjs(value).format('DD/MM/YYYY')}</span>
      {row.holiday && <Tag color="red">{t('attendance.punch.holiday')}</Tag>}
      {!row.holiday && row.weekend && <Tag>{t('attendance.punch.weekend')}</Tag>}
    </Space>
  );
}

function buildColumns(t: TFunction): ColumnsType<MyAttendanceDay> {
  return [
    {
      title: t('attendance.punch.date'),
      dataIndex: 'date',
      key: 'date',
      width: 130,
      render: (v: string, r) => dateCell(v, r, t),
    },
    {
      title: t('attendance.punch.shift'),
      dataIndex: 'shiftName',
      key: 'shiftName',
      width: 170,
      render: (name: string | null | undefined, row) =>
        name
          ? `${name} (${row.shiftStart ?? ''}–${row.shiftEnd ?? ''})`
          : t('attendance.punch.noShift'),
    },
    {
      title: t('attendance.punch.punches'),
      dataIndex: 'punches',
      key: 'punches',
      render: (punches: MyAttendanceDay['punches']) => (
        <Space wrap size={[4, 4]}>
          {punches.map((p) => (
            <Tag key={p.id} color={p.source === 'WEB' ? 'blue' : 'green'}>
              {formatTime(p.punchedAt)} ({p.source})
            </Tag>
          ))}
        </Space>
      ),
    },
    {
      title: t('attendance.punch.late'),
      dataIndex: 'lateMinutes',
      key: 'lateMinutes',
      width: 100,
      render: (m: number) => (m > 0 ? <Tag color="orange">{m}</Tag> : 0),
    },
    {
      title: t('attendance.punch.early'),
      dataIndex: 'earlyLeaveMinutes',
      key: 'earlyLeaveMinutes',
      width: 100,
      render: (m: number) => (m > 0 ? <Tag color="orange">{m}</Tag> : 0),
    },
    {
      title: t('attendance.punch.workday'),
      dataIndex: 'workday',
      key: 'workday',
      width: 90,
      render: (w: number) => <Tag color={w > 0 ? 'success' : 'default'}>{w}</Tag>,
    },
  ];
}

function SummaryStats({
  data,
  t,
}: {
  data: MyAttendanceCalendar | undefined;
  t: TFunction;
}): ReactElement | null {
  if (!data) {
    return null;
  }
  return (
    <Space size="large" wrap>
      <Statistic title={t('attendance.punch.standardWorkdays')} value={data.standardWorkdays} />
      <Statistic title={t('attendance.punch.totalWorkdays')} value={data.totalWorkdays} />
      <Statistic title={t('attendance.punch.totalLate')} value={data.totalLateMinutes} />
      <Statistic title={t('attendance.punch.totalEarly')} value={data.totalEarlyLeaveMinutes} />
    </Space>
  );
}

function PunchAlerts({
  lastPunchTime,
  outsideArea,
  onExplain,
  t,
}: {
  lastPunchTime: string | null;
  outsideArea: boolean;
  onExplain: () => void;
  t: TFunction;
}): ReactElement {
  return (
    <>
      {lastPunchTime && (
        <Alert
          type="success"
          showIcon
          title={t('attendance.punch.punchedAt', { time: lastPunchTime })}
        />
      )}
      {outsideArea && (
        <Alert
          type="error"
          showIcon
          title={t('attendance.errors.outsideAllowedArea')}
          action={
            <Button size="small" type="primary" onClick={onExplain}>
              {t('attendance.punch.explainButton')}
            </Button>
          }
        />
      )}
    </>
  );
}

function usePunchAction() {
  const notify = useNotify();
  const punch = useWebPunch();
  const [lastPunchTime, setLastPunchTime] = useState<string | null>(null);
  const [outsideArea, setOutsideArea] = useState(false);

  async function handlePunch(): Promise<void> {
    if (punch.isPending) {
      return;
    }
    setOutsideArea(false);
    try {
      const recorded = await punch.mutateAsync(await readBrowserLocation());
      const time = formatTime(recorded.punchedAt);
      setLastPunchTime(time);
      notify.success('attendance.punch.punchedAt', { time });
    } catch (err) {
      if (err instanceof ApiError && err.code === 'ATT_OUTSIDE_ALLOWED_AREA') {
        setOutsideArea(true);
        return;
      }
      notify.error(errorKey(err as Error));
    }
  }

  return { isPending: punch.isPending, lastPunchTime, outsideArea, handlePunch };
}

function CalendarCard({
  month,
  onMonthChange,
  calendar,
  t,
}: {
  month: string;
  onMonthChange: (m: string) => void;
  calendar: ReturnType<typeof useMyAttendanceCalendar>;
  t: TFunction;
}): ReactElement {
  return (
    <Card>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-4">
        <Space>
          <Typography.Text strong>{t('attendance.punch.month')}:</Typography.Text>
          <DatePicker
            picker="month"
            allowClear={false}
            value={dayjs(month, 'YYYY-MM')}
            onChange={(d) => {
              if (d) {
                onMonthChange(d.format('YYYY-MM'));
              }
            }}
          />
        </Space>
        <SummaryStats data={calendar.data} t={t} />
      </div>
      <Table
        rowKey="date"
        size="small"
        loading={calendar.isLoading}
        dataSource={calendar.data?.days ?? []}
        columns={buildColumns(t)}
        pagination={false}
      />
    </Card>
  );
}

/** Employee self-service web punch and monthly attendance calendar (US-20 AC1-AC3). */
export function MyAttendancePage(): ReactElement {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [month, setMonth] = useState(() => dayjs().format('YYYY-MM'));
  const calendar = useMyAttendanceCalendar(month);
  const { isPending, lastPunchTime, outsideArea, handlePunch } = usePunchAction();

  return (
    <Space orientation="vertical" size="middle" className="w-full">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Typography.Title level={3} className="!m-0">
          {t('attendance.punch.title')}
        </Typography.Title>
        <Button
          type="primary"
          size="large"
          icon={<ClockCircleOutlined />}
          loading={isPending}
          onClick={() => {
            void handlePunch();
          }}
        >
          {t('attendance.punch.button')}
        </Button>
      </div>
      <PunchAlerts
        lastPunchTime={lastPunchTime}
        outsideArea={outsideArea}
        onExplain={() => {
          void navigate(paths.newRequest);
        }}
        t={t}
      />
      <ErrorAlert error={calendar.error} />
      <CalendarCard month={month} onMonthChange={setMonth} calendar={calendar} t={t} />
    </Space>
  );
}
