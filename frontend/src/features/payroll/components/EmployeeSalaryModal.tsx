import { DatePicker, Form, Input, InputNumber, Modal, type FormInstance } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { useEffect, useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { MoneyInput } from '../../../shared/ui/MoneyInput';
import type { EmployeeSalary, EmployeeSalaryRequest } from '../api/useEmployeeSalaries';
import { PayrollErrorAlert } from './PayrollErrorAlert';

const MAX_SALARY_VND = 999_999_999_999;

interface FormValues {
  effectiveFrom: Dayjs;
  baseSalary: number;
  insuranceSalary: number;
  taxableAllowance?: number;
  nonTaxableAllowance?: number;
  dependentsCount?: number;
  allowanceDetail?: string;
  bankAccount?: string;
  bankName?: string;
  bankBranch?: string;
  note?: string;
}

interface Props {
  open: boolean;
  initial: EmployeeSalary | null;
  saving: boolean;
  error: Error | null;
  onCancel: () => void;
  onSave: (body: EmployeeSalaryRequest) => Promise<void>;
}

function trimOrNull(value: string | undefined): string | null {
  const trimmed = value?.trim();
  return trimmed && trimmed.length > 0 ? trimmed : null;
}

function toPayload(values: FormValues, version: number | null): EmployeeSalaryRequest {
  return {
    effectiveFrom: values.effectiveFrom.format('YYYY-MM-DD'),
    baseSalary: values.baseSalary,
    insuranceSalary: values.insuranceSalary,
    taxableAllowance: values.taxableAllowance ?? 0,
    nonTaxableAllowance: values.nonTaxableAllowance ?? 0,
    dependentsCount: values.dependentsCount ?? 0,
    allowanceDetail: trimOrNull(values.allowanceDetail),
    bankAccount: trimOrNull(values.bankAccount),
    bankName: trimOrNull(values.bankName),
    bankBranch: trimOrNull(values.bankBranch),
    note: trimOrNull(values.note),
    version,
  };
}

function initialValues(initial: EmployeeSalary | null): Partial<FormValues> {
  if (!initial) {
    return {
      effectiveFrom: dayjs().startOf('month'),
      taxableAllowance: 0,
      nonTaxableAllowance: 0,
      dependentsCount: 0,
    };
  }
  return {
    effectiveFrom: dayjs(initial.effectiveFrom),
    baseSalary: initial.baseSalary,
    insuranceSalary: initial.insuranceSalary,
    taxableAllowance: initial.taxableAllowance,
    nonTaxableAllowance: initial.nonTaxableAllowance,
    dependentsCount: initial.dependentsCount,
    allowanceDetail: initial.allowanceDetail ?? undefined,
    bankAccount: initial.bankAccount ?? undefined,
    bankName: initial.bankName ?? undefined,
    bankBranch: initial.bankBranch ?? undefined,
    note: initial.note ?? undefined,
  };
}

function BankFields(): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="grid grid-cols-1 gap-x-4 sm:grid-cols-3">
      <Form.Item name="bankAccount" label={t('payroll.salary.bankAccount')}>
        <Input maxLength={50} />
      </Form.Item>
      <Form.Item name="bankName" label={t('payroll.salary.bankName')}>
        <Input maxLength={120} />
      </Form.Item>
      <Form.Item name="bankBranch" label={t('payroll.salary.bankBranch')}>
        <Input maxLength={120} />
      </Form.Item>
    </div>
  );
}

function SalaryFormFields({
  form,
  initial,
}: {
  form: FormInstance<FormValues>;
  initial: EmployeeSalary | null;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Form<FormValues> form={form} layout="vertical" initialValues={initialValues(initial)}>
      <div className="grid grid-cols-1 gap-x-4 sm:grid-cols-2">
        <Form.Item
          name="effectiveFrom"
          label={t('payroll.salary.effectiveFrom')}
          rules={[{ required: true, message: t('payroll.salary.effectiveFromRequired') }]}
        >
          <DatePicker className="w-full" format="DD/MM/YYYY" />
        </Form.Item>
        <Form.Item name="dependentsCount" label={t('payroll.salary.dependentsCount')}>
          <InputNumber<number> className="w-full" min={0} max={50} precision={0} />
        </Form.Item>
        <Form.Item
          name="baseSalary"
          label={t('payroll.salary.baseSalary')}
          rules={[{ required: true, message: t('payroll.salary.baseSalaryRequired') }]}
        >
          <MoneyInput max={MAX_SALARY_VND} />
        </Form.Item>
        <Form.Item
          name="insuranceSalary"
          label={t('payroll.salary.insuranceSalary')}
          rules={[{ required: true, message: t('payroll.salary.insuranceSalaryRequired') }]}
        >
          <MoneyInput max={MAX_SALARY_VND} />
        </Form.Item>
        <Form.Item name="taxableAllowance" label={t('payroll.salary.taxableAllowance')}>
          <MoneyInput max={MAX_SALARY_VND} />
        </Form.Item>
        <Form.Item name="nonTaxableAllowance" label={t('payroll.salary.nonTaxableAllowance')}>
          <MoneyInput max={MAX_SALARY_VND} />
        </Form.Item>
      </div>
      <Form.Item name="allowanceDetail" label={t('payroll.salary.allowanceDetail')}>
        <Input maxLength={500} />
      </Form.Item>
      <BankFields />
      <Form.Item name="note" label={t('payroll.salary.note')} className="mb-0">
        <Input.TextArea rows={2} maxLength={500} />
      </Form.Item>
    </Form>
  );
}

/** Modal form to add or edit an effective-dated employee salary milestone (US-33). */
export function EmployeeSalaryModal({
  open,
  initial,
  saving,
  error,
  onCancel,
  onSave,
}: Props): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<FormValues>();
  const submittingRef = useRef(false);

  useEffect(() => {
    if (!saving) {
      submittingRef.current = false;
    }
  }, [saving, open]);

  const handleOk = (): void => {
    if (submittingRef.current || saving) return;
    submittingRef.current = true;
    void form
      .validateFields()
      .then((values) => onSave(toPayload(values, initial?.version ?? null)))
      .catch(() => undefined)
      .finally(() => {
        submittingRef.current = false;
      });
  };

  return (
    <Modal
      open={open}
      title={initial ? t('payroll.salary.edit') : t('payroll.salary.add')}
      okText={t('common.save')}
      cancelText={t('common.cancel')}
      confirmLoading={saving}
      width={680}
      destroyOnHidden
      onCancel={onCancel}
      onOk={handleOk}
    >
      <PayrollErrorAlert error={error} />
      <SalaryFormFields form={form} initial={initial} />
    </Modal>
  );
}
