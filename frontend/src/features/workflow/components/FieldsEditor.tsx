import { DeleteOutlined } from '@ant-design/icons';
import { Button, Form, Input, Select, Switch, Tag, Tooltip } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { IconButton } from '../../../shared/ui/IconButton';
import { FIELD_TYPES } from '../api/useRequestTypes';
import { NEW_FIELD, type TypeForm } from './typeForm';

const MAX_FIELDS = 30;

/** The system badge (with why it is locked) or the remove button of a field. */
function FieldEnd({
  system,
  editable,
  onRemove,
}: {
  system: boolean;
  editable: boolean;
  onRemove: () => void;
}): ReactElement | null {
  const { t } = useTranslation();
  if (system) {
    return (
      <Tooltip title={t('workflow.type.systemHint')}>
        <Tag className="mt-8" tabIndex={0}>
          {t('workflow.type.system')}
        </Tag>
      </Tooltip>
    );
  }
  if (!editable) {
    return null;
  }
  return (
    <div className="mt-7">
      <IconButton
        label={t('workflow.type.removeField')}
        icon={<DeleteOutlined />}
        onClick={onRemove}
      />
    </div>
  );
}

function FieldRow({
  name,
  editable,
  onRemove,
}: {
  name: number;
  editable: boolean;
  onRemove: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const form = Form.useFormInstance<TypeForm>();
  const system = Form.useWatch(['fields', name, 'system'], { form, preserve: true });
  const type = Form.useWatch(['fields', name, 'type'], form);
  const locked = !editable || system;
  return (
    <div className="flex flex-wrap items-start gap-3 rounded border border-border bg-surface p-3">
      <Form.Item
        className="mb-0 min-w-48 flex-1"
        label={t('workflow.type.fieldLabel')}
        name={[name, 'label']}
        rules={[{ required: true, whitespace: true, max: 100, message: t('workflow.required') }]}
      >
        <Input disabled={locked} />
      </Form.Item>
      <Form.Item className="mb-0 w-44" label={t('workflow.type.fieldType')} name={[name, 'type']}>
        <Select
          disabled={locked}
          options={FIELD_TYPES.map((value) => ({
            value,
            label: t(`workflow.fieldTypes.${value}`),
          }))}
        />
      </Form.Item>
      <Form.Item
        className="mb-0"
        label={t('workflow.type.fieldRequired')}
        name={[name, 'required']}
        valuePropName="checked"
      >
        <Switch disabled={locked} />
      </Form.Item>
      {type === 'SELECT' && (
        <Form.Item
          className="mb-0 min-w-56 flex-1"
          label={t('workflow.type.fieldOptions')}
          name={[name, 'options']}
          rules={[
            { required: true, type: 'array', min: 1, message: t('workflow.type.optionsHint') },
          ]}
        >
          <Select mode="tags" disabled={locked} placeholder={t('workflow.type.optionsHint')} />
        </Form.Item>
      )}
      <FieldEnd system={system} editable={editable} onRemove={onRemove} />
    </div>
  );
}

/** Fields of a request type (AC2, AC12): template system fields are locked, others free up to 30. */
export function FieldsEditor({ editable }: { editable: boolean }): ReactElement {
  const { t } = useTranslation();
  return (
    <Form.List name="fields">
      {(items, { add, remove }) => (
        <div className="flex flex-col gap-3">
          {items.map((item) => (
            <FieldRow
              key={item.key}
              name={item.name}
              editable={editable}
              onRemove={() => {
                remove(item.name);
              }}
            />
          ))}
          {editable && items.length < MAX_FIELDS && (
            <div>
              <Button
                onClick={() => {
                  add({ ...NEW_FIELD });
                }}
              >
                {t('workflow.type.addField')}
              </Button>
            </div>
          )}
        </div>
      )}
    </Form.List>
  );
}
