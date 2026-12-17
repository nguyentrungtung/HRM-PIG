import { SaveOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Form, InputNumber, Skeleton } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { useOvertimeRates, useUpdateOvertimeRates, type OvertimeRates } from '../api/usePayroll';
import { PayrollErrorAlert } from './PayrollErrorAlert';

interface FormValues {
  weekdayRate: number;
  weeklyOffRate: number;
  holidayRate: number;
}

function OvertimeForm({
  rates,
  canUpdate,
  saving,
  onSave,
}: {
  rates: OvertimeRates;
  canUpdate: boolean;
  saving: boolean;
  onSave: (values: FormValues) => void;
}): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<FormValues>();
  const rateRules = [{ required: true, type: 'number' as const, min: 100, max: 1000 }];

  return (
    <Form
      form={form}
      layout="vertical"
      disabled={!canUpdate}
      initialValues={{
        weekdayRate: rates.weekdayRate,
        weeklyOffRate: rates.weeklyOffRate,
        holidayRate: rates.holidayRate,
      }}
      onFinish={onSave}
    >
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <Form.Item
          name="weekdayRate"
          label={t('payroll.taxTables.overtime.weekday')}
          rules={rateRules}
        >
          <InputNumber<number> className="w-full" min={100} max={1000} />
        </Form.Item>
        <Form.Item
          name="weeklyOffRate"
          label={t('payroll.taxTables.overtime.weeklyOff')}
          rules={rateRules}
        >
          <InputNumber<number> className="w-full" min={100} max={1000} />
        </Form.Item>
        <Form.Item
          name="holidayRate"
          label={t('payroll.taxTables.overtime.holiday')}
          rules={rateRules}
        >
          <InputNumber<number> className="w-full" min={100} max={1000} />
        </Form.Item>
      </div>
      {canUpdate && (
        <Button type="primary" htmlType="submit" icon={<SaveOutlined />} loading={saving}>
          {t('payroll.taxTables.overtime.save')}
        </Button>
      )}
    </Form>
  );
}

/** Overtime rate multipliers configuration tab under payroll settings. */
export function OvertimeRatesTab({
  companyId,
  canUpdate,
}: {
  companyId: string;
  canUpdate: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const query = useOvertimeRates(companyId);
  const mutation = useUpdateOvertimeRates(companyId);

  const handleSave = (values: FormValues): void => {
    mutation.mutate(
      { ...values, version: query.data?.version ?? null },
      {
        onSuccess: () => {
          notify.success(t('payroll.taxTables.done.overtimeSaved'));
        },
      },
    );
  };

  return (
    <Card>
      <Alert className="mb-4" type="info" showIcon title={t('payroll.taxTables.overtime.hint')} />
      <PayrollErrorAlert error={query.error ?? mutation.error} />
      {query.isLoading || !query.data ? (
        <Skeleton active paragraph={{ rows: 3 }} />
      ) : (
        <OvertimeForm
          key={`${companyId}-${String(query.data.version ?? 'init')}`}
          rates={query.data}
          canUpdate={canUpdate}
          saving={mutation.isPending}
          onSave={handleSave}
        />
      )}
    </Card>
  );
}
