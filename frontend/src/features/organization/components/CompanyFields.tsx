import { Checkbox, Form, Input, InputNumber } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';

export const WEEK_DAYS = [1, 2, 3, 4, 5, 6, 7] as const;
const CODE = /^[A-Za-z0-9_-]+$/;
const PREFIX = /^[A-Z0-9]{1,10}$/;

/** Inputs of a company (CONG_TY): code, name, employee-code prefix, days off, reminder hours. */
export function CompanyFields(): ReactElement {
  const { t } = useTranslation();
  const required = { required: true, message: t('organization.required') };
  return (
    <>
      <Form.Item
        label={t('organization.companies.code')}
        name="code"
        tooltip={t('organization.companies.codeHint')}
        rules={[required, { max: 20, pattern: CODE, message: t('organization.codeFormat') }]}
      >
        <Input />
      </Form.Item>
      <Form.Item
        label={t('organization.companies.name')}
        name="name"
        rules={[required, { max: 200 }]}
      >
        <Input />
      </Form.Item>
      <Form.Item
        label={t('organization.companies.prefix')}
        name="employeeCodePrefix"
        tooltip={t('organization.companies.prefixHint')}
        normalize={(value: string) => value.toUpperCase()}
        rules={[required, { pattern: PREFIX, message: t('organization.companies.prefixFormat') }]}
      >
        <Input />
      </Form.Item>
      <Form.Item
        label={t('organization.companies.daysOff')}
        name="weeklyDaysOff"
        tooltip={t('organization.companies.daysOffHint')}
        rules={[{ ...required, type: 'array', min: 1 }]}
      >
        <Checkbox.Group
          options={WEEK_DAYS.map((d) => ({ value: d, label: t(`organization.days.${String(d)}`) }))}
        />
      </Form.Item>
      <Form.Item
        label={t('organization.companies.reminder')}
        name="approvalReminderHours"
        tooltip={t('organization.companies.reminderHint')}
        rules={[required]}
      >
        <InputNumber min={1} max={168} />
      </Form.Item>
    </>
  );
}
