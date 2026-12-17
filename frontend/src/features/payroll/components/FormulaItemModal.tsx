import { Form, Input, Modal, Select, type FormInstance } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { FormulaItemKind, FormulaItemRequest, PayrollVariable } from '../api/usePayroll';
import { FormulaEditor } from './FormulaEditor';

interface FormValues {
  code: string;
  name: string;
  kind: FormulaItemKind;
  expression: string;
}

interface Props {
  open: boolean;
  initial: FormulaItemRequest | null;
  nextOrder: number;
  variables: readonly PayrollVariable[];
  existingCodes: readonly string[];
  onCancel: () => void;
  onSave: (item: FormulaItemRequest) => void;
}

const CODE_REGEX = /^[a-z][a-z0-9_]{0,49}$/;
const KINDS: readonly FormulaItemKind[] = ['TAXABLE_INCOME', 'NON_TAXABLE_INCOME', 'DEDUCTION'];

function FormulaItemForm({
  form,
  initial,
  variables,
  otherCodes,
}: {
  form: FormInstance<FormValues>;
  initial: FormulaItemRequest | null;
  variables: readonly PayrollVariable[];
  otherCodes: readonly string[];
}): ReactElement {
  const { t } = useTranslation();
  const codeRules = [
    { required: true, message: t('payroll.formulas.editor.codeRequired') },
    { pattern: CODE_REGEX, message: t('payroll.formulas.editor.codePattern') },
  ];
  const nameRules = [{ required: true, message: t('payroll.formulas.editor.nameRequired') }];
  const exprRules = [
    { required: true, whitespace: true, message: t('payroll.formulas.editor.expressionRequired') },
  ];
  const kindOptions = KINDS.map((kind) => ({
    value: kind,
    label: t(`payroll.formulas.kinds.${kind}`),
  }));
  return (
    <Form
      form={form}
      layout="vertical"
      initialValues={{
        code: initial?.code ?? '',
        name: initial?.name ?? '',
        kind: initial?.kind ?? 'TAXABLE_INCOME',
        expression: initial?.expression ?? '',
      }}
    >
      <Form.Item name="code" label={t('payroll.formulas.editor.codeLabel')} rules={codeRules}>
        <Input maxLength={50} disabled={Boolean(initial)} />
      </Form.Item>
      <Form.Item name="name" label={t('payroll.formulas.editor.nameLabel')} rules={nameRules}>
        <Input maxLength={150} />
      </Form.Item>
      <Form.Item name="kind" label={t('payroll.formulas.editor.kindLabel')}>
        <Select options={kindOptions} />
      </Form.Item>
      <Form.Item
        name="expression"
        label={t('payroll.formulas.editor.expressionLabel')}
        rules={exprRules}
      >
        <FormulaEditor variables={variables} otherItemCodes={otherCodes} />
      </Form.Item>
    </Form>
  );
}

function FormulaItemDialog({
  open,
  initial,
  nextOrder,
  variables,
  existingCodes,
  onCancel,
  onSave,
}: Props): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<FormValues>();
  const otherCodes = existingCodes.filter((c) => c !== initial?.code);

  const handleOk = async (): Promise<void> => {
    const values = await form.validateFields();
    onSave({
      code: values.code.trim(),
      name: values.name.trim(),
      kind: values.kind,
      displayOrder: initial?.displayOrder ?? nextOrder,
      expression: values.expression.trim(),
    });
  };

  return (
    <Modal
      open={open}
      destroyOnHidden
      title={initial ? t('payroll.formulas.editItem') : t('payroll.formulas.addItem')}
      okText={t('common.save')}
      cancelText={t('common.cancel')}
      onCancel={onCancel}
      onOk={() => {
        void handleOk();
      }}
      width={680}
    >
      <FormulaItemForm
        form={form}
        initial={initial}
        variables={variables}
        otherCodes={otherCodes}
      />
    </Modal>
  );
}

/** Modal for adding or editing one payroll formula item (US-30). */
export function FormulaItemModal(props: Props): ReactElement | null {
  if (!props.open) return null;
  return <FormulaItemDialog key={props.initial?.code ?? '__new__'} {...props} />;
}
