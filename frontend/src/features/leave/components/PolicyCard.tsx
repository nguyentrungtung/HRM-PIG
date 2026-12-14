import { Button, Card, Form, InputNumber, Switch } from 'antd';
import { useEffect, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { useLeavePolicy, useUpdateLeavePolicy, type LeavePolicyRequest } from '../api/useLeave';
import { ErrorAlert } from './ErrorAlert';

type PolicyForm = Omit<LeavePolicyRequest, 'version'>;

function PolicyFormFields(): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name="baseDays"
        label={t('leave.policy.baseDays')}
        tooltip={t('leave.policy.baseHint')}
        rules={[{ required: true }]}
      >
        <InputNumber min={0} max={365} step={0.5} />
      </Form.Item>
      <Form.Item
        name="seniorityBonusDays"
        label={t('leave.policy.bonusDays')}
        tooltip={t('leave.policy.bonusHint')}
        rules={[{ required: true }]}
      >
        <InputNumber min={0} max={60} step={0.5} />
      </Form.Item>
      <Form.Item
        name="seniorityStepYears"
        label={t('leave.policy.stepYears')}
        tooltip={t('leave.policy.stepHint')}
        rules={[{ required: true }]}
      >
        <InputNumber min={1} max={50} precision={0} />
      </Form.Item>
      <Form.Item
        name="accrueMonthly"
        tooltip={t('leave.policy.accrueHint')}
        label={t('leave.policy.accrueMonthly')}
        valuePropName="checked"
      >
        <Switch />
      </Form.Item>
      <Form.Item
        name="carryOverExpiryDay"
        label={t('leave.policy.expiryDay')}
        tooltip={t('leave.policy.expiryHint')}
        rules={[{ required: true }]}
      >
        <InputNumber min={1} max={31} precision={0} />
      </Form.Item>
      <Form.Item
        name="carryOverExpiryMonth"
        label={t('leave.policy.expiryMonth')}
        rules={[{ required: true }]}
      >
        <InputNumber min={1} max={12} precision={0} />
      </Form.Item>
    </>
  );
}

/** Company leave policy form for HR (US-18): days per year, seniority bonus, monthly accrual, carry-over deadline. */
export function PolicyCard({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<PolicyForm>();
  const policy = useLeavePolicy(companyId);
  const update = useUpdateLeavePolicy(companyId);

  useEffect(() => {
    if (policy.data) {
      form.setFieldsValue(policy.data);
    }
  }, [policy.data, form]);

  const save = (values: PolicyForm): void => {
    if (update.isPending || !policy.data) {
      return;
    }
    update.mutate(
      { ...values, version: policy.data.version },
      {
        onSuccess: () => {
          notify.success('leave.done.policy');
        },
      },
    );
  };

  return (
    <Card className="mb-4" title={t('leave.policy.title')} loading={policy.isLoading}>
      <ErrorAlert error={policy.error ?? update.error} />
      <Form form={form} layout="inline" onFinish={save} className="gap-y-2">
        <PolicyFormFields />
        <Button type="primary" htmlType="submit" loading={update.isPending}>
          {t('leave.policy.save')}
        </Button>
      </Form>
    </Card>
  );
}
