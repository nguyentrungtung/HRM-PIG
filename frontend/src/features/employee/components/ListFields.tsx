import { Button, DatePicker, Form, Input, InputNumber } from 'antd';
import type { FormListFieldData } from 'antd/es/form';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useRules } from './ProfileFields';

const MAX_DEPENDENTS = 20;
const MAX_EDUCATION = 10;
const CELL = 'mb-0 min-w-32 flex-1';

interface RowProps {
  field: FormListFieldData;
  onRemove: () => void;
}

/** One dependent: name, relation, birth date, tax code (sensitive). */
function DependentRow({ field, onRemove }: RowProps): ReactElement {
  const { t } = useTranslation();
  const { required, digits } = useRules();
  return (
    <div className="mb-2 flex flex-wrap items-start gap-2">
      <Form.Item className={CELL} name={[field.name, 'fullName']} rules={[required]}>
        <Input
          aria-label={t('employee.fields.fullName')}
          placeholder={t('employee.fields.fullName')}
        />
      </Form.Item>
      <Form.Item className={CELL} name={[field.name, 'relation']} rules={[required]}>
        <Input
          aria-label={t('employee.fields.relation')}
          placeholder={t('employee.fields.relation')}
        />
      </Form.Item>
      <Form.Item className={CELL} name={[field.name, 'dateOfBirth']}>
        <DatePicker
          className="w-full"
          aria-label={t('employee.fields.dateOfBirth')}
          format="DD/MM/YYYY"
        />
      </Form.Item>
      <Form.Item
        className={CELL}
        name={[field.name, 'taxCode']}
        rules={[digits(/^\d{10,13}$/, 'taxCode')]}
      >
        <Input
          aria-label={t('employee.fields.taxCode')}
          placeholder={t('employee.fields.taxCode')}
        />
      </Form.Item>
      <Button onClick={onRemove}>{t('employee.form.remove')}</Button>
    </div>
  );
}

/** One degree: level, school, major, graduation year. */
function EducationRow({ field, onRemove }: RowProps): ReactElement {
  const { t } = useTranslation();
  const { required } = useRules();
  return (
    <div className="mb-2 flex flex-wrap items-start gap-2">
      <Form.Item className={CELL} name={[field.name, 'level']} rules={[required]}>
        <Input aria-label={t('employee.fields.level')} placeholder={t('employee.fields.level')} />
      </Form.Item>
      <Form.Item className={CELL} name={[field.name, 'school']} rules={[required]}>
        <Input aria-label={t('employee.fields.school')} placeholder={t('employee.fields.school')} />
      </Form.Item>
      <Form.Item className={CELL} name={[field.name, 'major']}>
        <Input aria-label={t('employee.fields.major')} placeholder={t('employee.fields.major')} />
      </Form.Item>
      <Form.Item className={CELL} name={[field.name, 'graduationYear']}>
        <InputNumber
          className="w-full"
          aria-label={t('employee.fields.graduationYear')}
          placeholder={t('employee.fields.graduationYear')}
          min={1950}
          max={2100}
        />
      </Form.Item>
      <Button onClick={onRemove}>{t('employee.form.remove')}</Button>
    </div>
  );
}

interface ListSectionProps {
  name: 'dependents' | 'education';
  max: number;
  Row: (props: RowProps) => ReactElement;
}

function ListSection({ name, max, Row }: ListSectionProps): ReactElement {
  const { t } = useTranslation();
  return (
    <Form.List name={name}>
      {(fields, { add, remove }) => (
        <section className="mb-4">
          <h2 className="mb-2 font-medium">{t(`employee.tabs.${name}`)}</h2>
          {fields.map((field) => (
            <Row
              key={field.key}
              field={field}
              onRemove={() => {
                remove(field.name);
              }}
            />
          ))}
          {fields.length < max && (
            <Button
              onClick={() => {
                add({});
              }}
            >
              {t(`employee.form.add.${name}`)}
            </Button>
          )}
        </section>
      )}
    </Form.List>
  );
}

/** Dependents for personal income tax (at most 20). */
export function DependentList(): ReactElement {
  return <ListSection name="dependents" max={MAX_DEPENDENTS} Row={DependentRow} />;
}

/** Education history (at most 10). */
export function EducationList(): ReactElement {
  return <ListSection name="education" max={MAX_EDUCATION} Row={EducationRow} />;
}
