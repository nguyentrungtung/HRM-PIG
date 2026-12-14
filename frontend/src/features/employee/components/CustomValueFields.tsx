import { DatePicker, Form, Input, InputNumber, Select } from 'antd';
import type { Rule } from 'antd/es/form';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { CustomField } from '../api/useCustomFields';

const DATE_FORMAT = 'DD/MM/YYYY';
const MAX_TEXT = 500;

function input(field: CustomField): ReactElement {
  switch (field.type) {
    case 'NUMBER':
      return <InputNumber className="w-full" stringMode />;
    case 'DATE':
      return <DatePicker className="w-full" format={DATE_FORMAT} />;
    case 'SELECT':
      return <Select allowClear options={field.options.map((o) => ({ value: o, label: o }))} />;
    case 'TEXT':
      return <Input maxLength={MAX_TEXT} />;
  }
}

/** "Thông tin khác": the company's custom fields (US-03); required ones are checked on save. */
export function CustomValueFields({
  fields,
}: {
  fields: readonly CustomField[];
}): ReactElement | null {
  const { t } = useTranslation();
  if (fields.length === 0) {
    return null;
  }
  const required: Rule = { required: true, message: t('employee.form.required') };
  return (
    <fieldset className="mb-4">
      <legend className="mb-2 font-semibold">{t('employee.custom.section')}</legend>
      <div className="grid gap-x-4 md:grid-cols-2">
        {fields.map((f) => (
          <Form.Item
            key={f.id}
            className="mb-3"
            label={f.name}
            name={['customValues', f.id]}
            rules={f.required ? [required] : []}
          >
            {input(f)}
          </Form.Item>
        ))}
      </div>
    </fieldset>
  );
}
