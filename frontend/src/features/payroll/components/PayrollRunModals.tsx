import { useQueryClient } from '@tanstack/react-query';
import { Alert, Form, Input, Modal } from 'antd';
import { useEffect, useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { ExcelImportPanel } from '../../../shared/ui/ExcelImportPanel';
import { MoneyInput } from '../../../shared/ui/MoneyInput';
import { useNotify } from '../../../shared/ui/useNotify';
import {
  useReopenPayrollRun,
  useUpdatePayslipAdjustment,
  type PayrollRunDetail,
  type PayslipSummary,
} from '../api/usePayrollRuns';
import { PayrollErrorAlert } from './PayrollErrorAlert';

const MAX_ADJ = 100_000_000_000;

export function emptyToNull(raw: string | undefined): string | null {
  const s = raw?.trim() ?? '';
  return s.length > 0 ? s : null;
}

/** Runs an async submit handler guarded by a synchronous ref lock against double-clicks. */
export function useLockedSubmit(fn: () => Promise<void>): () => void {
  const lock = useRef(false);
  return () => {
    if (lock.current) return;
    lock.current = true;
    void fn()
      .catch(() => undefined)
      .finally(() => {
        lock.current = false;
      });
  };
}

interface AdjForm {
  bonusAmount: number;
  otherDeductionAmount: number;
  adjustmentNote?: string;
}

function useSyncSlipForm(
  slip: PayslipSummary | null,
  form: ReturnType<typeof Form.useForm<AdjForm>>[0],
  resetMutation: () => void,
): void {
  const syncedKey = useRef<string | null>(null);
  useEffect(() => {
    if (!slip) {
      syncedKey.current = null;
      return;
    }
    const key = `${slip.id}:${String(slip.version)}`;
    if (key === syncedKey.current) return;
    syncedKey.current = key;
    resetMutation();
    form.setFieldsValue({
      bonusAmount: slip.bonusAmount,
      otherDeductionAmount: slip.otherDeductionAmount,
      adjustmentNote: slip.adjustmentNote ?? '',
    });
  }, [slip, form, resetMutation]);
}

/** Inline bonus & other-deduction editor for one DRAFT payslip (AC3). */
export function PayslipAdjustmentModal(props: {
  companyId: string | undefined;
  runId: string;
  payslip: PayslipSummary | null;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const update = useUpdatePayslipAdjustment(props.companyId, props.runId);
  const [form] = Form.useForm<AdjForm>();
  const slip = props.payslip;
  useSyncSlipForm(slip, form, update.reset);

  const handleOk = useLockedSubmit(async () => {
    if (!slip) return;
    const v = await form.validateFields();
    const body = {
      version: slip.version,
      bonusAmount: v.bonusAmount,
      otherDeductionAmount: v.otherDeductionAmount,
      adjustmentNote: emptyToNull(v.adjustmentNote),
    };
    await update.mutateAsync({ payslipId: slip.id, body });
    notify.success(t('payroll.runs.adjust.saved'));
    props.onClose();
  });
  return (
    <Modal
      open={Boolean(slip)}
      destroyOnHidden
      title={t('payroll.runs.adjust.title', { name: slip?.employeeName ?? '' })}
      okText={t('common.save')}
      cancelText={t('common.cancel')}
      confirmLoading={update.isPending}
      onOk={handleOk}
      onCancel={props.onClose}
    >
      <PayrollErrorAlert error={update.error} />
      <Form form={form} layout="vertical">
        <Form.Item
          name="bonusAmount"
          label={t('payroll.runs.adjust.bonus')}
          rules={[{ required: true }]}
        >
          <MoneyInput min={0} max={MAX_ADJ} />
        </Form.Item>
        <Form.Item
          name="otherDeductionAmount"
          label={t('payroll.runs.adjust.otherDeduction')}
          rules={[{ required: true }]}
        >
          <MoneyInput min={0} max={MAX_ADJ} />
        </Form.Item>
        <Form.Item name="adjustmentNote" label={t('payroll.runs.adjust.note')}>
          <Input.TextArea rows={2} maxLength={500} showCount />
        </Form.Item>
      </Form>
    </Modal>
  );
}

/** Excel import dialog for bulk bonus / other-deduction adjustments (AC3). */
export function AdjustmentImportModal(props: {
  open: boolean;
  companyId: string | undefined;
  runId: string;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const qc = useQueryClient();
  const notify = useNotify();
  return (
    <Modal
      open={props.open}
      title={t('payroll.runs.importModal.title')}
      footer={null}
      onCancel={props.onClose}
    >
      <ExcelImportPanel
        title={t('payroll.runs.importModal.title')}
        hint={t('payroll.runs.importModal.hint')}
        templateUrl="/api/v1/payroll-adjustment-import-template"
        uploadPath={`/companies/${props.companyId ?? ''}/payroll-runs/${props.runId}/adjustments/import`}
        onImported={() => {
          void qc.invalidateQueries({ queryKey: ['payroll'] });
          notify.success(t('payroll.runs.importModal.done'));
        }}
      />
    </Modal>
  );
}

/** Mandatory-reason reopen modal for CLOSED payroll runs (AC6, BR-29). */
export function ReopenPayrollModal(props: {
  open: boolean;
  companyId: string | undefined;
  run: PayrollRunDetail;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const reopen = useReopenPayrollRun(props.companyId, props.run.id);
  const [form] = Form.useForm<{ reason: string }>();
  const { reset } = reopen;
  useEffect(() => {
    if (!props.open) return;
    reset();
    form.resetFields();
  }, [props.open, form, reset]);
  const handleOk = useLockedSubmit(async () => {
    const { reason } = await form.validateFields();
    await reopen.mutateAsync({ version: props.run.version, reason: reason.trim() });
    notify.success(t('payroll.runs.reopenModal.done'));
    props.onClose();
  });

  return (
    <Modal
      open={props.open}
      destroyOnHidden
      title={t('payroll.runs.reopenModal.title', { month: props.run.month })}
      okText={t('payroll.runs.reopen')}
      cancelText={t('common.cancel')}
      confirmLoading={reopen.isPending}
      onOk={handleOk}
      onCancel={props.onClose}
    >
      <Alert
        className="mb-3"
        type="warning"
        showIcon
        title={t('payroll.runs.reopenModal.warning')}
      />
      <PayrollErrorAlert error={reopen.error} />
      <Form form={form} layout="vertical">
        <Form.Item
          name="reason"
          label={t('payroll.runs.reopenModal.reason')}
          rules={[
            {
              required: true,
              whitespace: true,
              message: t('payroll.runs.reopenModal.reasonRequired'),
            },
          ]}
        >
          <Input.TextArea rows={3} maxLength={500} showCount />
        </Form.Item>
      </Form>
    </Modal>
  );
}
