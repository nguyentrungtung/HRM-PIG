import { DatePicker, Form, Input, Select, TreeSelect } from 'antd';
import type { Rule } from 'antd/es/form';
import dayjs, { type Dayjs } from 'dayjs';
import type { TFunction } from 'i18next';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { buildTree, useUnits } from '../../organization';
import { EmployeeSelect } from '../../../shared/ui/EmployeeSelect';
import { useCompanies } from '../../workspace';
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

/**
 * Company and unit. The company is fixed: a new record joins the working company (TASK-057). On an existing record the
 * unit is `locked`: it changes through a transfer (TASK-018).
 */
export function PlacementFields({ locked = false }: { locked?: boolean }): ReactElement {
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
          disabled
          options={(companies.data ?? []).map((c) => ({ value: c.id, label: c.name }))}
        />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.unit')}
        name="unitId"
        rules={[pick]}
        extra={locked ? t('employee.fields.transferHint') : undefined}
      >
        <TreeSelect
          disabled={!companyId || locked}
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
        <DatePicker
          className="w-full"
          format={DATE_FORMAT}
          disabledDate={(day) => day.isAfter(dayjs(), 'day')}
        />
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
        tooltip={t('employee.hints.nationalId')}
        rules={[required, digits(/^\d{12}$/, 'nationalId')]}
      >
        <Input inputMode="numeric" />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.phone')}
        name="phone"
        tooltip={t('employee.hints.phone')}
        rules={[required, digits(/^0\d{9}$/, 'phone')]}
      >
        <Input inputMode="tel" />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.email')}
        name="email"
        tooltip={t('employee.hints.email')}
        rules={[required, { type: 'email', max: 254, message: t('employee.form.invalid.email') }]}
      >
        <Input type="email" />
      </Form.Item>
    </>
  );
}

interface JobFieldsProps {
  /** The record being edited: it cannot be its own manager. */
  employeeId?: string;
  /** Name of the current direct manager, shown before the search loads it. */
  managerName?: string | null;
  /** Existing record: title and manager change through a transfer (TASK-018). */
  locked?: boolean;
}

/** Hire date (after the birth date), job title and direct manager (TASK-026 Q1). */
/** The hire date comes after the date of birth. */
function afterBirthRule(t: TFunction): Rule {
  return ({ getFieldValue }) => ({
    validator: async (_, value: Dayjs | undefined) => {
      const born = getFieldValue('dateOfBirth') as Dayjs | undefined;
      if (value && born && !value.isAfter(born, 'day')) {
        throw new Error(t('employee.form.invalid.hireDate'));
      }
      await Promise.resolve();
    },
  });
}

export function JobFields({
  employeeId,
  managerName,
  locked = false,
}: JobFieldsProps): ReactElement {
  const { t } = useTranslation();
  const companyId = Form.useWatch<string | undefined>('companyId', Form.useFormInstance());
  const { required, pick } = useRules();
  const afterBirth = afterBirthRule(t);
  return (
    <>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.hireDate')}
        name="hireDate"
        tooltip={t('employee.hints.hireDate')}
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
        <Input disabled={locked} />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.attendanceCode')}
        name="attendanceCode"
        tooltip={t('employee.hints.attendanceCode')}
        rules={[{ max: 50 }]}
      >
        <Input />
      </Form.Item>
      <Form.Item
        className={ITEM}
        label={t('employee.fields.manager')}
        name="managerId"
        extra={t(locked ? 'employee.fields.transferHint' : 'employee.fields.managerHint')}
      >
        <EmployeeSelect
          companyId={companyId}
          excludeId={employeeId}
          selectedName={managerName}
          disabled={locked}
        />
      </Form.Item>
    </>
  );
}
