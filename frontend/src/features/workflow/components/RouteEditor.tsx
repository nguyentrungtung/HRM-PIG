import { ArrowDownOutlined, ArrowUpOutlined, DeleteOutlined } from '@ant-design/icons';
import { Alert, Button, Form, Input, Select } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { EmployeeSelect } from '../../../shared/ui/EmployeeSelect';
import { IconButton } from '../../../shared/ui/IconButton';
import {
  APPROVER_KINDS,
  conditionFields,
  operatorsFor,
  type RequestTypeField,
} from '../api/useRequestTypes';
import { NEW_STEP, type TypeForm } from './typeForm';

const MAX_STEPS = 10;
const NUMBER = /^-?\d+(\.\d+)?$/;

interface StepRowProps {
  name: number;
  index: number;
  count: number;
  companyId: string;
  /** Saved number / select fields a condition may test. */
  fields: readonly RequestTypeField[];
  editable: boolean;
  move: (from: number, to: number) => void;
  remove: (index: number) => void;
}

function StepTools({ index, count, move, remove }: StepRowProps): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="flex gap-1">
      {index > 0 && (
        <IconButton
          label={t('workflow.type.moveUp')}
          icon={<ArrowUpOutlined />}
          onClick={() => {
            move(index, index - 1);
          }}
        />
      )}
      {index < count - 1 && (
        <IconButton
          label={t('workflow.type.moveDown')}
          icon={<ArrowDownOutlined />}
          onClick={() => {
            move(index, index + 1);
          }}
        />
      )}
      <IconButton
        label={t('workflow.type.removeStep')}
        icon={<DeleteOutlined />}
        onClick={() => {
          remove(index);
        }}
      />
    </div>
  );
}

/** Operator and value of a condition on one field. */
function ConditionTest({
  name,
  field,
  editable,
}: {
  name: number;
  field: RequestTypeField;
  editable: boolean;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        className="mb-0 w-32"
        label={t('workflow.type.operator')}
        name={[name, 'condition', 'operator']}
        rules={[{ required: true, message: t('workflow.required') }]}
      >
        <Select
          disabled={!editable}
          options={operatorsFor(field.type).map((value) => ({
            value,
            label: t(`workflow.operators.${value}`),
          }))}
        />
      </Form.Item>
      <Form.Item
        className="mb-0 min-w-40"
        label={t('workflow.type.value')}
        name={[name, 'condition', 'value']}
        rules={[
          { required: true, whitespace: true, message: t('workflow.required') },
          ...(field.type === 'NUMBER'
            ? [{ pattern: NUMBER, message: t('workflow.type.numberHint') }]
            : []),
        ]}
      >
        {field.type === 'SELECT' ? (
          <Select
            disabled={!editable}
            options={field.options.map((value) => ({ value, label: value }))}
          />
        ) : (
          <Input disabled={!editable} inputMode="decimal" />
        )}
      </Form.Item>
    </>
  );
}

/** Condition of a step (AC3, Q4): a number field with = ≠ > ≥ < ≤, or a choice with = / ≠; empty = always. */
function ConditionFields({ name, fields, editable }: StepRowProps): ReactElement {
  const { t } = useTranslation();
  const form = Form.useFormInstance<TypeForm>();
  const fieldId = Form.useWatch(['steps', name, 'condition', 'fieldId'], form);
  const field = fields.find((f) => f.id === fieldId);
  return (
    <div className="flex flex-wrap gap-3">
      <Form.Item
        className="mb-0 min-w-56"
        label={t('workflow.type.conditionField')}
        name={[name, 'condition', 'fieldId']}
        extra={t('workflow.type.conditionHint')}
      >
        <Select
          allowClear
          disabled={!editable}
          placeholder={t('workflow.type.always')}
          options={fields.map((f) => ({ value: f.id, label: f.label }))}
          onChange={() => {
            form.setFieldValue(['steps', name, 'condition', 'operator'], undefined);
            form.setFieldValue(['steps', name, 'condition', 'value'], undefined);
          }}
        />
      </Form.Item>
      {field && <ConditionTest name={name} field={field} editable={editable} />}
    </div>
  );
}

function StepRow(props: StepRowProps): ReactElement {
  const { name, index, companyId, editable } = props;
  const { t } = useTranslation();
  const form = Form.useFormInstance<TypeForm>();
  const kind = Form.useWatch(['steps', name, 'approverKind'], form);
  const approverName = Form.useWatch(['steps', name, 'approverName'], { form, preserve: true });
  return (
    <div className="flex flex-col gap-2 rounded border border-border bg-surface p-3">
      <div className="flex items-center justify-between">
        <span className="font-medium">{t('workflow.type.step', { n: index + 1 })}</span>
        {editable && <StepTools {...props} />}
      </div>
      <div className="flex flex-wrap gap-3">
        <Form.Item
          className="mb-0 min-w-64"
          label={t('workflow.type.approver')}
          name={[name, 'approverKind']}
        >
          <Select
            disabled={!editable}
            options={APPROVER_KINDS.map((value) => ({
              value,
              label: t(`workflow.approverKinds.${value}`),
            }))}
          />
        </Form.Item>
        {kind === 'EMPLOYEE' && (
          <Form.Item
            className="mb-0 min-w-64"
            label={t('workflow.type.employee')}
            name={[name, 'approverEmployeeId']}
            rules={[{ required: true, message: t('workflow.required') }]}
          >
            <EmployeeSelect companyId={companyId} selectedName={approverName} />
          </Form.Item>
        )}
      </div>
      <ConditionFields {...props} />
    </div>
  );
}

/** The sequential route of a request type (AC3, US-12): up to 10 steps, each with an optional condition. */
export function RouteEditor({
  companyId,
  fields,
  editable,
}: {
  companyId: string;
  fields: readonly RequestTypeField[];
  editable: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const testable = conditionFields(fields);
  return (
    <Form.List name="steps">
      {(items, { add, remove, move }) => (
        <div className="flex flex-col gap-3">
          {items.length === 0 && <Alert type="info" showIcon title={t('workflow.type.noSteps')} />}
          {items.map((item, index) => (
            <StepRow
              key={item.key}
              name={item.name}
              index={index}
              count={items.length}
              companyId={companyId}
              fields={testable}
              editable={editable}
              move={move}
              remove={remove}
            />
          ))}
          {editable && items.length < MAX_STEPS && (
            <div>
              <Button
                onClick={() => {
                  add({ ...NEW_STEP, condition: { fieldId: null } });
                }}
              >
                {t('workflow.type.addStep')}
              </Button>
            </div>
          )}
        </div>
      )}
    </Form.List>
  );
}
