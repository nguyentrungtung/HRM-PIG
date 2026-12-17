import {
  BankOutlined,
  CheckCircleOutlined,
  FileExcelOutlined,
  ReloadOutlined,
  RollbackOutlined,
  SendOutlined,
  UnlockOutlined,
  UploadOutlined,
} from '@ant-design/icons';
import { Button, Space, Typography } from 'antd';
import { useRef, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import {
  downloadPayrollBinary,
  usePayrollRunAction,
  type PayrollRunDetail,
} from '../api/usePayrollRuns';
import { PayrollCalcTag, PayrollStatusTag } from './PayslipBreakdownView';

export interface PayrollRunHeaderProps {
  run: PayrollRunDetail;
  companyId: string | undefined;
  canUpdate: boolean;
  canApprove: boolean;
  onImport: () => void;
  onReopen: () => void;
  onBankExport: () => void;
  onError: (err: Error | null) => void;
}

type ExecFn = (fn: () => Promise<PayrollRunDetail>, ok: string) => Promise<void>;

function DraftActions(props: PayrollRunHeaderProps & { exec: ExecFn }): ReactElement {
  const { run, companyId, exec } = props;
  const { t } = useTranslation();
  const recalc = usePayrollRunAction(companyId, run.id, 'recalculate');
  const submit = usePayrollRunAction(companyId, run.id, 'submit');
  const busy = run.calcStatus === 'PENDING' || run.calcStatus === 'CALCULATING';
  const doRecalc = (): void => {
    void exec(() => recalc.mutateAsync(run.version), 'payroll.runs.done.recalculated');
  };
  const doSubmit = (): void => {
    void exec(() => submit.mutateAsync(run.version), 'payroll.runs.done.submitted');
  };
  return (
    <>
      <Button
        icon={<ReloadOutlined />}
        loading={recalc.isPending}
        disabled={busy}
        onClick={doRecalc}
      >
        {t('payroll.runs.recalculate')}
      </Button>
      <Button icon={<UploadOutlined />} disabled={busy} onClick={props.onImport}>
        {t('payroll.runs.importAdjustments')}
      </Button>
      <Button
        type="primary"
        icon={<SendOutlined />}
        loading={submit.isPending}
        disabled={run.calcStatus !== 'READY' || run.totalEmployees <= 0}
        onClick={doSubmit}
      >
        {t('payroll.runs.submit')}
      </Button>
    </>
  );
}

function StatusActions(props: PayrollRunHeaderProps & { exec: ExecFn }): ReactElement | null {
  const { run, companyId, canUpdate, canApprove, exec } = props;
  const { t } = useTranslation();
  const confirm = useConfirm();
  const withdraw = usePayrollRunAction(companyId, run.id, 'withdraw');
  const close = usePayrollRunAction(companyId, run.id, 'close');

  if (run.status === 'DRAFT' && canUpdate) return <DraftActions {...props} />;
  if (run.status === 'PENDING_APPROVAL' && canUpdate) {
    const doWithdraw = (): void => {
      void exec(() => withdraw.mutateAsync(run.version), 'payroll.runs.done.withdrawn');
    };
    return (
      <Button icon={<RollbackOutlined />} loading={withdraw.isPending} onClick={doWithdraw}>
        {t('payroll.runs.withdraw')}
      </Button>
    );
  }
  if (run.status === 'APPROVED' && canApprove) {
    const askClose = (): void => {
      confirm({
        title: t('payroll.runs.closeConfirmTitle', { month: run.month }),
        description: t('payroll.runs.closeConfirmText'),
        confirmText: t('payroll.runs.close'),
        tone: 'primary',
        onConfirm: () => exec(() => close.mutateAsync(run.version), 'payroll.runs.done.closed'),
      });
    };
    return (
      <Button
        type="primary"
        icon={<CheckCircleOutlined />}
        loading={close.isPending}
        onClick={askClose}
      >
        {t('payroll.runs.close')}
      </Button>
    );
  }
  if (run.status === 'CLOSED') {
    return (
      <>
        <Button type="primary" icon={<BankOutlined />} onClick={props.onBankExport}>
          {t('payroll.runs.bankExport')}
        </Button>
        {canApprove ? (
          <Button icon={<UnlockOutlined />} onClick={props.onReopen}>
            {t('payroll.runs.reopen')}
          </Button>
        ) : null}
      </>
    );
  }
  return null;
}

/** Header bar with status badges and lifecycle/export actions for a payroll run (US-34/35). */
export function PayrollRunHeader(props: PayrollRunHeaderProps): ReactElement {
  const { run, companyId, onError } = props;
  const { t } = useTranslation();
  const notify = useNotify();
  const [exporting, setExporting] = useState(false);
  const lock = useRef(false);

  const exec: ExecFn = async (fn, okKey) => {
    if (lock.current) return;
    lock.current = true;
    onError(null);
    try {
      await fn();
      notify.success(t(okKey));
    } catch (e) {
      onError(e instanceof Error ? e : new Error(String(e)));
    } finally {
      lock.current = false;
    }
  };

  const exportSummary = (): void => {
    if (!companyId) return;
    setExporting(true);
    onError(null);
    void downloadPayrollBinary(
      `/companies/${companyId}/payroll-runs/${run.id}/export`,
      `bang-luong-${run.month}.xlsx`,
    )
      .catch((e: unknown) => {
        onError(e instanceof Error ? e : new Error(String(e)));
      })
      .finally(() => {
        setExporting(false);
      });
  };

  return (
    <div className="flex flex-wrap items-start justify-between gap-3">
      <div>
        <Space wrap align="center">
          <Typography.Title level={3} className="m-0!">
            {t('payroll.runs.month')} {run.month}
          </Typography.Title>
          <PayrollStatusTag status={run.status} />
          <PayrollCalcTag status={run.calcStatus} />
        </Space>
        <Typography.Text type="secondary" className="block">
          {t('payroll.runs.versions', { ts: run.timesheetVersion, f: run.formulaVersion })}
        </Typography.Text>
      </div>
      <div className="flex flex-wrap items-center gap-2">
        <StatusActions {...props} exec={exec} />
        <Button icon={<FileExcelOutlined />} loading={exporting} onClick={exportSummary}>
          {t('payroll.runs.exportSummary')}
        </Button>
      </div>
    </div>
  );
}
