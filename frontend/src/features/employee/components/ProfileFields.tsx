import { DatePicker, Form, Input, Select, TreeSelect } from 'antd';
import type { Rule } from 'antd/es/form';
import type { Dayjs } from 'dayjs';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { buildTree, useCompanies, useUnits } from '../../organization';
import { GENDERS } from '../api/useEmployees';

const ITEM = 'mb-3';
const DATE_FORMAT = 'DD/MM/YYYY';

/** Validation rules with i18n messages, mirroring the contract (BR-07). */
export function useRules(): {
  required: Rule;
  pick: Rule;
  digits: (pattern: RegExp, name: string) => Rule;
} {
  const { t } = useTranslation();
  return {
    required: { required: true, whitespace: true, message: t('employee.form.required') },
    pick: { required: true, message: t('employee.form.required') },
    digits: (pattern, name) => ({ pattern, message: t(`employee.form.invalid.${name}`) }),
  };
}

/** Company and unit; the company is fixed once the record exists (transfers: TASK-018). */
export function PlacementFields({ editing }: { editing: boolean }): ReactElement {
  const { t } = useTranslation();
  const form = Form.useFormInstance();
  const { pick } = useRules();
  const companyId = Form.useWatch<string | undefined>('companyId', form);
  const companies = useCompanies();
  const units = useUnits(companyId);
  return (
    <>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.company')}
        name="companyId"
        rules={[pick]}
      >
        <Select
          disabled={editing}
          options={(companies.data ?? []).map((c) => ({ value: c.id, label: c.name }))}
          onChange={() => {
            form.setFieldValue('unitId', undefined);
          }}
        />
      </Form.Item>
      <Form.Item className={ITEM} label={t('employee.fields.unit')} name="unitId" rules={[pick]}>
        <TreeSelect
          disabled={!companyId}
          treeDefaultExpandAll
          fieldNames={{ value: 'key', label: 'title' }}
          treeData={buildTree(units.data ?? [])}
        />
      </Form.Item>
    </>
  );
}

/** Name, birth date and gender. */
export function PersonFields(): ReactElement {
  const { t } = useTranslation();
  const { required, pick } = useRules();
  return (
    <>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.fullName')}
        name="fullName"
        rules={[required, { max: 150 }]}
      >
        <Input />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.dateOfBirth')}
        name="dateOfBirth"
        rules={[pick]}
      >
        <DatePicker className="w-full" format={DATE_FORMAT} />
      </Form.Item>
      <Form.Item className={ITEM} label={t('employee.fields.gender')} name="gender" rules={[pick]}>
        <Select options={GENDERS.map((g) => ({ value: g, label: t(`employee.genders.${g}`) }))} />
      </Form.Item>
    </>
  );
}

/** National id, phone and e-mail (the e-mail links the login account). */
export function ContactFields(): ReactElement {
  const { t } = useTranslation();
  const { required, digits } = useRules();
  return (
    <>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.nationalId')}
        name="nationalId"
        rules={[required, digits(/^\d{12}$/, 'nationalId')]}
      >
        <Input inputMode="numeric" />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.phone')}
        name="phone"
        rules={[required, digits(/^0\d{9}$/, 'phone')]}
      >
        <Input inputMode="tel" />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.email')}
        name="email"
        rules={[required, { type: 'email', max: 254, message: t('employee.form.invalid.email') }]}
      >
        <Input type="email" />
      </Form.Item>
    </>
  );
}

/** Hire date (after the birth date) and job title. */
export function JobFields(): ReactElement {
  const { t } = useTranslation();
  const { required, pick } = useRules();
  const afterBirth: Rule = ({ getFieldValue }) => ({
    validator: async (_, value: Dayjs | undefined) => {
      const born = getFieldValue('dateOfBirth') as Dayjs | undefined;
      if (value && born && !value.isAfter(born, 'day')) {
        throw new Error(t('employee.form.invalid.hireDate'));
      }
      await Promise.resolve();
    },
  });
  return (
    <>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.hireDate')}
        name="hireDate"
        dependencies={['dateOfBirth']}
        rules={[pick, afterBirth]}
      >
        <DatePicker className="w-full" format={DATE_FORMAT} />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.jobTitle')}
        name="jobTitle"
        rules={[required, { max: 100 }]}
      >
        <Input />
      </Form.Item>
    </>
  );
}
