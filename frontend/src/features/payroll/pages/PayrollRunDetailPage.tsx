import { EditOutlined, EyeOutlined } from '@ant-design/icons';
import {
  Alert,
  Button,
  Card,
  Drawer,
  Input,
  Progress,
  Skeleton,
  Space,
  Steps,
  Table,
  Tag,
  Typography,
} from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useParams } from 'react-router';
import { formatVnd } from '../../../shared/ui/money';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import {
  downloadPayrollBinary,
  usePayrollRun,
  useRunPayslip,
  useRunPayslips,
  type PayrollRunDetail,
  type PayslipSummary,
} from '../api/usePayrollRuns';
import { BankExportModal } from '../components/BankExportModal';
import { PayrollErrorAlert } from '../components/PayrollErrorAlert';
import { PayrollRunHeader } from '../components/PayrollRunHeader';
import {
  AdjustmentImportModal,
  PayslipAdjustmentModal,
  ReopenPayrollModal,
} from '../components/PayrollRunModals';
import { PayslipBreakdownView } from '../components/PayslipBreakdownView';

const vnd = (v: number): ReactElement => <span className="font-mono">{formatVnd(v)}</span>;
const MONEY_COLS: readonly [string, keyof PayslipSummary][] = [
  ['bonus', 'bonusAmount'],
  ['otherDeduction', 'otherDeductionAmount'],
  ['gross', 'grossAmount'],
  ['insurance', 'insuranceAmount'],
  ['pit', 'pitAmount'],
];

type Overlay =
  | { kind: 'drawer'; id: string }
  | { kind: 'adjust'; slip: PayslipSummary }
  | { kind: 'import' | 'reopen' | 'bank' }
  | null;

function RunAlerts({ run }: { run: PayrollRunDetail }): ReactElement {
  const { t } = useTranslation();
  const pct =
    run.totalEmployees > 0
      ? Math.min(100, Math.round((run.processedEmployees / run.totalEmployees) * 100))
      : 0;
  const banners: readonly ['error' | 'warning' | 'info', string | null][] = [
    [
      'error',
      run.calcStatus === 'FAILED'
        ? t('payroll.runs.calcFailed', { error: run.calcError ?? '' })
        : null,
    ],
    [
      'warning',
      run.lastRejectionReason
        ? t('payroll.runs.rejectedBanner', { reason: run.lastRejectionReason })
        : null,
    ],
    [
      'info',
      run.lastReopenReason
        ? t('payroll.runs.reopenedBanner', { count: run.reopenCount, reason: run.lastReopenReason })
        : null,
    ],
  ];
  return (
    <>
      {run.calcStatus === 'PENDING' || run.calcStatus === 'CALCULATING' ? (
        <Card size="small">
          <Typography.Text>
            {t('payroll.runs.calculating', {
              done: run.processedEmployees,
              total: run.totalEmployees,
            })}
          </Typography.Text>
          <Progress percent={pct} status="active" />
        </Card>
      ) : null}
      {banners.map(([type, title]) =>
        title ? <Alert key={type} type={type} showIcon title={title} /> : null,
      )}
    </>
  );
}

function RunKpisAndSteps({ run }: { run: PayrollRunDetail }): ReactElement {
  const { t } = useTranslation();
  const kpis: readonly [string, string][] = [
    ['payroll.runs.employees', String(run.totalEmployees)],
    ['payroll.runs.totalGross', formatVnd(run.totalGross)],
    ['payroll.runs.totalPit', formatVnd(run.totalPit)],
    ['payroll.runs.totalNet', formatVnd(run.totalNet)],
  ];
  const st = (s: string): 'finish' | 'error' | 'process' | 'wait' =>
    s === 'APPROVED' ? 'finish' : s === 'REJECTED' ? 'error' : s === 'WAITING' ? 'process' : 'wait';
  return (
    <div className="space-y-3">
      <RunAlerts run={run} />
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
        {kpis.map(([k, val]) => (
          <Card key={k} size="small" className="min-w-0">
            <Typography.Text type="secondary">{t(k)}</Typography.Text>
            <Typography.Title level={4} className="m-0! font-mono">
              {val}
            </Typography.Title>
          </Card>
        ))}
      </div>
      {run.approvalSteps.length > 0 ? (
        <Card size="small" title={t('payroll.runs.approvalTimeline')}>
          <Steps
            size="small"
            items={run.approvalSteps.map((s) => ({
              title: s.approverNames.join(', ') || `#${String(s.position)}`,
              description: s.decidedByName
                ? `${s.decidedByName}${s.reason ? ` — ${s.reason}` : ''}`
                : s.state,
              status: st(s.state),
            }))}
          />
        </Card>
      ) : null}
    </div>
  );
}

function SlipRowActions({
  r,
  canEdit,
  onInspect,
  onAdjust,
}: {
  r: PayslipSummary;
  canEdit: boolean;
  onInspect: (id: string) => void;
  onAdjust: (s: PayslipSummary) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Space size="small">
      <Button
        size="small"
        icon={<EyeOutlined />}
        onClick={() => {
          onInspect(r.id);
        }}
      >
        {t('payroll.runs.viewDetail')}
      </Button>
      {canEdit ? (
        <Button
          size="small"
          icon={<EditOutlined />}
          onClick={() => {
            onAdjust(r);
          }}
        >
          {t('payroll.runs.editAdjustment')}
        </Button>
      ) : null}
    </Space>
  );
}

function slipCols(
  t: TFunction,
  canEdit: boolean,
  onInspect: (id: string) => void,
  onAdjust: (s: PayslipSummary) => void,
): ColumnsType<PayslipSummary> {
  return [
    {
      title: t('payroll.runs.cols.employee'),
      render: (_, r) => (
        <div>
          <strong>
            {r.employeeCode} — {r.employeeName}
          </strong>
          {r.missingSalaryProfile ? (
            <div className="mt-1">
              <Tag color="#b45309">{t('payroll.runs.missingSalary')}</Tag>
            </div>
          ) : null}
        </div>
      ),
    },
    {
      title: t('payroll.runs.cols.unit'),
      dataIndex: 'unitName',
      render: (v: string | null) => v ?? '—',
    },
    {
      title: t('payroll.runs.cols.paidUnits'),
      align: 'right',
      render: (_, r) => `${String(r.paidUnits)}/${String(r.standardUnits)}`,
    },
    ...MONEY_COLS.map(([k, f]) => ({
      title: t(`payroll.runs.cols.${k}`),
      dataIndex: f,
      align: 'right' as const,
      render: vnd,
    })),
    {
      title: t('payroll.runs.cols.net'),
      dataIndex: 'netAmount',
      align: 'right',
      render: (v: number) => <strong className="font-mono">{formatVnd(v)}</strong>,
    },
    {
      title: t('payroll.runs.cols.actions'),
      render: (_, r) => (
        <SlipRowActions r={r} canEdit={canEdit} onInspect={onInspect} onAdjust={onAdjust} />
      ),
    },
  ];
}

function PayslipTableSection(props: {
  companyId: string;
  run: PayrollRunDetail;
  canEdit: boolean;
  onInspect: (id: string) => void;
  onAdjust: (slip: PayslipSummary) => void;
}): ReactElement {
  const { t } = useTranslation();
  const [q, setQ] = useState('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const slips = useRunPayslips(props.companyId, props.run.id, { q, page, size });
  return (
    <div className="space-y-3">
      <Input.Search
        allowClear
        placeholder={t('payroll.runs.searchPlaceholder')}
        className="max-w-sm"
        value={q}
        onChange={(e) => {
          setQ(e.target.value);
          setPage(0);
        }}
      />
      <Table<PayslipSummary>
        rowKey="id"
        loading={slips.isLoading}
        scroll={{ x: 'max-content' }}
        dataSource={slips.data?.content ?? []}
        columns={slipCols(t, props.canEdit, props.onInspect, props.onAdjust)}
        pagination={{
          current: page + 1,
          pageSize: size,
          total: slips.data?.totalElements ?? 0,
          showSizeChanger: true,
          onChange: (p, s) => {
            setPage(p - 1);
            setSize(s);
          },
        }}
      />
    </div>
  );
}

function PayslipDrawer(props: {
  companyId: string;
  run: PayrollRunDetail;
  payslipId: string | undefined;
  onClose: () => void;
  onError: (err: Error) => void;
}): ReactElement {
  const { t } = useTranslation();
  const d = useRunPayslip(props.companyId, props.run.id, props.payslipId);
  const [busy, setBusy] = useState(false);
  const onPdf = (): void => {
    const slip = d.data;
    if (!slip) return;
    setBusy(true);
    void downloadPayrollBinary(
      `/companies/${props.companyId}/payroll-runs/${props.run.id}/payslips/${slip.id}/pdf`,
      `phieu-luong-${props.run.month}-${slip.employeeCode}.pdf`,
    )
      .catch((e: unknown) => {
        props.onError(e instanceof Error ? e : new Error(String(e)));
      })
      .finally(() => {
        setBusy(false);
      });
  };
  return (
    <Drawer
      open={Boolean(props.payslipId)}
      size="large"
      title={t('payroll.runs.viewDetail')}
      onClose={props.onClose}
    >
      {d.isLoading ? (
        <Skeleton active />
      ) : d.isError ? (
        <PayrollErrorAlert error={d.error} />
      ) : d.data ? (
        <PayslipBreakdownView payslip={d.data} downloadingPdf={busy} onDownloadPdf={onPdf} />
      ) : null}
    </Drawer>
  );
}

function RunOverlays({
  companyId,
  run,
  ov,
  canCreate,
  onClose,
  onError,
}: {
  companyId: string;
  run: PayrollRunDetail;
  ov: Overlay;
  canCreate: boolean;
  onClose: () => void;
  onError: (e: Error) => void;
}): ReactElement {
  return (
    <>
      <PayslipDrawer
        companyId={companyId}
        run={run}
        payslipId={ov?.kind === 'drawer' ? ov.id : undefined}
        onClose={onClose}
        onError={onError}
      />
      <PayslipAdjustmentModal
        companyId={companyId}
        runId={run.id}
        payslip={ov?.kind === 'adjust' ? ov.slip : null}
        onClose={onClose}
      />
      <AdjustmentImportModal
        open={ov?.kind === 'import'}
        companyId={companyId}
        runId={run.id}
        onClose={onClose}
      />
      <ReopenPayrollModal
        open={ov?.kind === 'reopen'}
        companyId={companyId}
        run={run}
        onClose={onClose}
      />
      <BankExportModal
        open={ov?.kind === 'bank'}
        companyId={companyId}
        run={run}
        canManage={canCreate}
        onClose={onClose}
      />
    </>
  );
}

function RunWorkspace({
  companyId,
  run,
}: {
  companyId: string;
  run: PayrollRunDetail;
}): ReactElement {
  const me = useMe().data;
  const canUpdate = can(me, companyId, 'PAYROLL:UPDATE');
  const [err, setErr] = useState<Error | null>(null);
  const [ov, setOv] = useState<Overlay>(null);
  return (
    <div className="min-w-0 max-w-full space-y-4 overflow-x-hidden">
      <PayrollRunHeader
        run={run}
        companyId={companyId}
        canUpdate={canUpdate}
        canApprove={can(me, companyId, 'PAYROLL:APPROVE')}
        onImport={() => {
          setOv({ kind: 'import' });
        }}
        onReopen={() => {
          setOv({ kind: 'reopen' });
        }}
        onBankExport={() => {
          setOv({ kind: 'bank' });
        }}
        onError={setErr}
      />
      <PayrollErrorAlert error={err} />
      <RunKpisAndSteps run={run} />
      <PayslipTableSection
        companyId={companyId}
        run={run}
        canEdit={run.status === 'DRAFT' && canUpdate}
        onInspect={(id) => {
          setOv({ kind: 'drawer', id });
        }}
        onAdjust={(slip) => {
          setOv({ kind: 'adjust', slip });
        }}
      />
      <RunOverlays
        companyId={companyId}
        run={run}
        ov={ov}
        canCreate={can(me, companyId, 'PAYROLL:CREATE')}
        onClose={() => {
          setOv(null);
        }}
        onError={setErr}
      />
    </div>
  );
}

function PayrollRunDetailContent({
  companyId,
  runId,
}: {
  companyId: string;
  runId: string | undefined;
}): ReactElement {
  const { t } = useTranslation();
  const q = usePayrollRun(companyId, runId);
  if (q.isLoading) return <Skeleton active paragraph={{ rows: 8 }} />;
  if (q.isError || !q.data) {
    return (
      <Alert
        type="error"
        showIcon
        title={t('payroll.errors.runNotFound')}
        action={
          <Button
            size="small"
            onClick={() => {
              void q.refetch();
            }}
          >
            {t('common.retry')}
          </Button>
        }
      />
    );
  }
  return <RunWorkspace companyId={companyId} run={q.data} />;
}

/** HR payroll run review workspace: KPIs, progress, approval steps, payslips, drawer (US-34/35). */
export function PayrollRunDetailPage(): ReactElement | null {
  const { t } = useTranslation();
  const { id: runId } = useParams();
  const me = useMe();
  const { companyId } = useWorkingCompany();
  if (!companyId) return null;
  if (me.isLoading) return <Skeleton active paragraph={{ rows: 4 }} />;
  if (!can(me.data, companyId, 'PAYROLL:VIEW') || !can(me.data, companyId, 'SENSITIVE:VIEW')) {
    return <Alert type="error" showIcon title={t('payroll.errors.forbidden')} />;
  }
  return (
    <PayrollRunDetailContent
      key={`${companyId}:${runId ?? ''}`}
      companyId={companyId}
      runId={runId}
    />
  );
}
