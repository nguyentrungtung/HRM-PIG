import { Form, Input } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useRules } from './ProfileFields';

const ITEM = 'mb-3';

/** Optional fields of BR-07; tax code, social insurance number and bank account are sensitive. */
export function MoneyFields(): ReactElement {
  const { t } = useTranslation();
  const { digits } = useRules();
  return (
    <>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.taxCode')}
        name="taxCode"
        tooltip={t('employee.hints.taxCode')}
        rules={[digits(/^\d{10,13}$/, 'taxCode')]}
      >
        <Input inputMode="numeric" />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.socialInsuranceNo')}
        name="socialInsuranceNo"
        tooltip={t('employee.hints.socialInsuranceNo')}
        rules={[digits(/^\d{10}$/, 'socialInsuranceNo')]}
      >
        <Input inputMode="numeric" />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.bankAccount')}
        name="bankAccount"
        tooltip={t('employee.hints.bankAccount')}
        rules={[digits(/^\d{1,30}$/, 'bankAccount')]}
      >
        <Input inputMode="numeric" />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.bankName')}
        name="bankName"
        rules={[{ max: 100 }]}
      >
        <Input />
      </Form.Item>
    </>
  );
}

/** Address and the emergency contact. */
export function AddressFields(): ReactElement {
  const { t } = useTranslation();
  const { digits } = useRules();
  return (
    <>
      <Form.Item
        className={`${ITEM} md:col-span-2`}
        label={t('employee.fields.address')}
        name="address"
        rules={[{ max: 500 }]}
      >
        <Input />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.emergencyName')}
        name={['emergencyContact', 'name']}
        rules={[{ max: 150 }]}
      >
        <Input />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.emergencyRelation')}
        name={['emergencyContact', 'relation']}
        rules={[{ max: 50 }]}
      >
        <Input />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.emergencyPhone')}
        name={['emergencyContact', 'phone']}
        rules={[digits(/^0\d{9}$/, 'phone')]}
      >
        <Input inputMode="tel" />
      </Form.Item>
    </>
  );
}
