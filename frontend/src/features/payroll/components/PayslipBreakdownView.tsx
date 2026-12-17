import { DownloadOutlined } from '@ant-design/icons';
import { Button, Descriptions, Table, Tag, Typography } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { formatVnd } from '../../../shared/ui/money';
import type {
  PayrollCalcStatus,
  PayrollRunStatus,
  PayslipDetail,
  PayslipLine,
} from '../api/usePayrollRuns';

const STATUS_HEX: Record<PayrollRunStatus, string> = {
  DRAFT: '#475569',
  PENDING_APPROVAL: '#b45309',
  APPROVED: '#1d4ed8',
  CLOSED: '#15803d',
};

const CALC_HEX: Record<PayrollCalcStatus, string> = {
  PENDING: '#0369a1',
  CALCULATING: '#0369a1',
  READY: '#15803d',
  FAILED: '#b91c1c',
};

/** High-contrast WCAG 2.1 AA tag for payroll run lifecycle status. */
export function PayrollStatusTag({ status }: { status: PayrollRunStatus }): ReactElement {
  const { t } = useTranslation();
  return <Tag color={STATUS_HEX[status]}>{t(`payroll.runs.statusLabels.${status}`)}</Tag>;
}

/** High-contrast WCAG 2.1 AA tag for background calculation status. */
export function PayrollCalcTag({ status }: { status: PayrollCalcStatus }): ReactElement {
  const { t } = useTranslation();
  return <Tag color={CALC_HEX[status]}>{t(`payroll.runs.calcLabels.${status}`)}</Tag>;
}

function buildRows(p: PayslipDetail): readonly [string, string][] {
  const bank = p.bankName ? (p.bankBranch ? `${p.bankName} — ${p.bankBranch}` : p.bankName) : '—';
  return [
    ['payroll.myPayslips.workSummary', `${String(p.standardUnits)} / ${String(p.paidUnits)}`],
    ['payroll.myPayslips.bankInfo', bank],
    ['payroll.runs.cols.gross', formatVnd(p.grossAmount)],
    ['payroll.runs.cols.bonus', formatVnd(p.bonusAmount)],
    ['payroll.runs.cols.insurance', formatVnd(p.insuranceAmount)],
    ['payroll.runs.cols.taxable', formatVnd(p.taxableIncomeAmount)],
    ['payroll.runs.cols.pit', formatVnd(p.pitAmount)],
    ['payroll.runs.cols.otherDeduction', formatVnd(p.otherDeductionAmount)],
  ];
}

interface BreakdownProps {
  payslip: PayslipDetail;
  onDownloadPdf?: () => void;
  downloadingPdf?: boolean;
}

function lineCols(t: (key: string) => string): ColumnsType<PayslipLine> {
  return [
    { title: t('payroll.myPayslips.itemName'), dataIndex: 'name', key: 'n' },
    {
      title: t('payroll.myPayslips.itemKind'),
      dataIndex: 'kind',
      key: 'k',
      render: (k: PayslipLine['kind']) => t(`payroll.myPayslips.kinds.${k}`),
    },
    {
      title: t('payroll.myPayslips.itemAmount'),
      dataIndex: 'amount',
      key: 'a',
      align: 'right',
      render: (v: number) => <span className="font-mono">{formatVnd(v)}</span>,
    },
  ];
}

/** Reusable itemized payslip breakdown for HR detail drawer and employee self-service (US-34/36). */
export function PayslipBreakdownView({
  payslip: p,
  onDownloadPdf,
  downloadingPdf,
}: BreakdownProps): ReactElement {
  const { t } = useTranslation();
  const sorted = [...p.items].sort((a, b) => a.displayOrder - b.displayOrder);
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <Typography.Title level={5} className="m-0!">
            {p.employeeCode} — {p.employeeName}
          </Typography.Title>
          <Typography.Text type="secondary">
            {p.unitName ?? '—'} · {p.month}
          </Typography.Text>
        </div>
        {onDownloadPdf ? (
          <Button
            type="primary"
            icon={<DownloadOutlined />}
            loading={downloadingPdf}
            onClick={onDownloadPdf}
          >
            {t('payroll.myPayslips.downloadPdf')}
          </Button>
        ) : null}
      </div>
      <Descriptions size="small" bordered column={{ xs: 1, sm: 2 }}>
        {buildRows(p).map(([k, val]) => (
          <Descriptions.Item key={k} label={t(k)}>
            {val}
          </Descriptions.Item>
        ))}
        <Descriptions.Item label={t('payroll.runs.cols.net')} span={2}>
          <Typography.Text strong className="text-base">
            {formatVnd(p.netAmount)}
          </Typography.Text>
        </Descriptions.Item>
        {p.adjustmentNote ? (
          <Descriptions.Item label={t('payroll.myPayslips.note')} span={2}>
            {p.adjustmentNote}
          </Descriptions.Item>
        ) : null}
      </Descriptions>
      <Table<PayslipLine>
        size="small"
        rowKey="code"
        pagination={false}
        scroll={{ x: 'max-content' }}
        dataSource={sorted}
        columns={lineCols(t)}
      />
    </div>
  );
}
