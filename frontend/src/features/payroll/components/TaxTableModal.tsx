import { DeleteOutlined, PlusOutlined } from '@ant-design/icons';
import {
  Button,
  DatePicker,
  Form,
  Input,
  InputNumber,
  Modal,
  Space,
  Typography,
  type FormInstance,
} from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { MoneyInput } from '../../../shared/ui/MoneyInput';
import type {
  InsuranceItemPayload,
  PitBracketPayload,
  TaxTable,
  TaxTableRequest,
  TaxTableType,
} from '../api/usePayroll';
import { PayrollErrorAlert } from './PayrollErrorAlert';

interface Props {
  open: boolean;
  tableType: TaxTableType;
  initial: TaxTable | null;
  saving: boolean;
  error: Error | null;
  onCancel: () => void;
  onSave: (body: TaxTableRequest) => void;
}

const DEFAULT_INSURANCE: InsuranceItemPayload[] = [
  { code: 'BHXH', employeeRatePct: 8, capAmount: 46_800_000 },
  { code: 'BHYT', employeeRatePct: 1.5, capAmount: 46_800_000 },
  { code: 'BHTN', employeeRatePct: 1, capAmount: 99_200_000 },
];

const DEFAULT_BRACKETS: PitBracketPayload[] = [
  { level: 1, fromAmount: 0, toAmount: 5_000_000, ratePct: 5 },
  { level: 2, fromAmount: 5_000_000, toAmount: null, ratePct: 10 },
];

function InsuranceFields({
  items,
  onChange,
}: {
  items: InsuranceItemPayload[];
  onChange: (next: InsuranceItemPayload[]) => void;
}): ReactElement {
  const { t } = useTranslation();
  const patch = (idx: number, diff: Partial<InsuranceItemPayload>): void => {
    onChange(items.map((it, i) => (i === idx ? { ...it, ...diff } : it)));
  };
  return (
    <div className="space-y-3">
      {items.map((item, idx) => (
        <div key={item.code} className="grid grid-cols-3 items-end gap-3">
          <Form.Item label={t('payroll.taxTables.insurance.code')} className="mb-0">
            <Input value={item.code} disabled />
          </Form.Item>
          <Form.Item label={t('payroll.taxTables.insurance.rate')} className="mb-0">
            <InputNumber<number>
              className="w-full"
              min={0}
              max={100}
              step={0.1}
              value={item.employeeRatePct}
              onChange={(v) => {
                patch(idx, { employeeRatePct: v ?? 0 });
              }}
            />
          </Form.Item>
          <Form.Item label={t('payroll.taxTables.insurance.cap')} className="mb-0">
            <MoneyInput
              value={item.capAmount}
              onChange={(v) => {
                patch(idx, { capAmount: v ?? 0 });
              }}
            />
          </Form.Item>
        </div>
      ))}
    </div>
  );
}

function PitBracketRow({
  bracket,
  index,
  canRemove,
  onPatch,
  onRemove,
}: {
  bracket: PitBracketPayload;
  index: number;
  canRemove: boolean;
  onPatch: (diff: Partial<PitBracketPayload>) => void;
  onRemove: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const label = (key: string) => (index === 0 ? t(key) : undefined);
  return (
    <div className="grid grid-cols-12 items-end gap-2">
      <Typography.Text strong className="col-span-1">
        #{bracket.level}
      </Typography.Text>
      <Form.Item label={label('payroll.taxTables.pit.from')} className="col-span-4 mb-0">
        <MoneyInput
          value={bracket.fromAmount}
          onChange={(v) => {
            onPatch({ fromAmount: v ?? 0 });
          }}
        />
      </Form.Item>
      <Form.Item label={label('payroll.taxTables.pit.to')} className="col-span-4 mb-0">
        <MoneyInput
          value={bracket.toAmount ?? undefined}
          onChange={(v) => {
            onPatch({ toAmount: v });
          }}
        />
      </Form.Item>
      <Form.Item label={label('payroll.taxTables.pit.rate')} className="col-span-2 mb-0">
        <InputNumber<number>
          className="w-full"
          min={0}
          max={100}
          value={bracket.ratePct}
          onChange={(v) => {
            onPatch({ ratePct: v ?? 0 });
          }}
        />
      </Form.Item>
      <Button
        type="text"
        danger
        className="col-span-1"
        icon={<DeleteOutlined />}
        disabled={!canRemove}
        aria-label={t('common.delete')}
        onClick={onRemove}
      />
    </div>
  );
}

function PitBracketsFields({
  brackets,
  onChange,
}: {
  brackets: PitBracketPayload[];
  onChange: (next: PitBracketPayload[]) => void;
}): ReactElement {
  const { t } = useTranslation();
  const patch = (idx: number, diff: Partial<PitBracketPayload>): void => {
    onChange(brackets.map((b, i) => (i === idx ? { ...b, ...diff } : b)));
  };
  const addBracket = (): void => {
    const prev = brackets.at(-1);
    const nextFrom = prev?.toAmount ?? prev?.fromAmount ?? 0;
    onChange([
      ...brackets,
      { level: brackets.length + 1, fromAmount: nextFrom, toAmount: null, ratePct: 15 },
    ]);
  };
  const removeBracket = (idx: number): void => {
    onChange(brackets.filter((_, i) => i !== idx).map((b, i) => ({ ...b, level: i + 1 })));
  };
  return (
    <div className="space-y-2">
      {brackets.map((b, idx) => (
        <PitBracketRow
          key={b.level}
          bracket={b}
          index={idx}
          canRemove={brackets.length > 1}
          onPatch={(diff) => {
            patch(idx, diff);
          }}
          onRemove={() => {
            removeBracket(idx);
          }}
        />
      ))}
      <Button icon={<PlusOutlined />} onClick={addBracket}>
        {t('payroll.taxTables.pit.addBracket')}
      </Button>
    </div>
  );
}

function DeductionFields(): ReactElement {
  const { t } = useTranslation();
  return (
    <Space orientation="vertical" className="w-full">
      <Form.Item
        name="selfDeduction"
        label={t('payroll.taxTables.deduction.self')}
        rules={[{ required: true }]}
      >
        <MoneyInput />
      </Form.Item>
      <Form.Item
        name="dependentDeduction"
        label={t('payroll.taxTables.deduction.dependent')}
        rules={[{ required: true }]}
      >
        <MoneyInput />
      </Form.Item>
    </Space>
  );
}

interface ModalFormValues {
  effectiveFrom: Dayjs;
  note?: string;
  selfDeduction?: number;
  dependentDeduction?: number;
}

function defaultModalValues(initial: TaxTable | null): ModalFormValues {
  return {
    effectiveFrom: initial ? dayjs(initial.effectiveFrom) : dayjs(),
    note: initial?.note ?? '',
    selfDeduction: initial?.familyDeduction?.selfDeduction ?? 11_000_000,
    dependentDeduction: initial?.familyDeduction?.dependentDeduction ?? 4_400_000,
  };
}

function TypeSection({
  tableType,
  insuranceItems,
  pitBrackets,
  onInsuranceChange,
  onPitChange,
}: {
  tableType: TaxTableType;
  insuranceItems: InsuranceItemPayload[];
  pitBrackets: PitBracketPayload[];
  onInsuranceChange: (next: InsuranceItemPayload[]) => void;
  onPitChange: (next: PitBracketPayload[]) => void;
}): ReactElement {
  if (tableType === 'INSURANCE') {
    return <InsuranceFields items={insuranceItems} onChange={onInsuranceChange} />;
  }
  if (tableType === 'PIT_BRACKET') {
    return <PitBracketsFields brackets={pitBrackets} onChange={onPitChange} />;
  }
  return <DeductionFields />;
}

function TaxTableModalBody({
  form,
  tableType,
  initial,
  error,
  insuranceItems,
  pitBrackets,
  onInsuranceChange,
  onPitChange,
}: {
  form: FormInstance<ModalFormValues>;
  tableType: TaxTableType;
  initial: TaxTable | null;
  error: Error | null;
  insuranceItems: InsuranceItemPayload[];
  pitBrackets: PitBracketPayload[];
  onInsuranceChange: (next: InsuranceItemPayload[]) => void;
  onPitChange: (next: PitBracketPayload[]) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <PayrollErrorAlert error={error} />
      <Form form={form} layout="vertical" initialValues={defaultModalValues(initial)}>
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <Form.Item
            name="effectiveFrom"
            label={t('payroll.taxTables.effectiveFrom')}
            rules={[{ required: true, message: t('payroll.taxTables.effectiveFromRequired') }]}
          >
            <DatePicker format="DD/MM/YYYY" className="w-full" allowClear={false} />
          </Form.Item>
          <Form.Item name="note" label={t('payroll.taxTables.note')}>
            <Input maxLength={500} />
          </Form.Item>
        </div>
        <TypeSection
          tableType={tableType}
          insuranceItems={insuranceItems}
          pitBrackets={pitBrackets}
          onInsuranceChange={onInsuranceChange}
          onPitChange={onPitChange}
        />
      </Form>
    </>
  );
}

function buildPayload(opts: {
  tableType: TaxTableType;
  values: ModalFormValues;
  insuranceItems: InsuranceItemPayload[];
  pitBrackets: PitBracketPayload[];
  version?: number;
}): TaxTableRequest {
  const trimmedNote = opts.values.note?.trim();
  return {
    tableType: opts.tableType,
    effectiveFrom: opts.values.effectiveFrom.format('YYYY-MM-DD'),
    note: trimmedNote && trimmedNote.length > 0 ? trimmedNote : null,
    insurance: opts.tableType === 'INSURANCE' ? { items: opts.insuranceItems } : null,
    pit: opts.tableType === 'PIT_BRACKET' ? { brackets: opts.pitBrackets } : null,
    familyDeduction:
      opts.tableType === 'FAMILY_DEDUCTION'
        ? {
            selfDeduction: opts.values.selfDeduction ?? 0,
            dependentDeduction: opts.values.dependentDeduction ?? 0,
          }
        : null,
    version: opts.version ?? null,
  };
}

/** Modal to create or update an effective-dated insurance, PIT, or deduction table (US-32). */
export function TaxTableModal({
  open,
  tableType,
  initial,
  saving,
  error,
  onCancel,
  onSave,
}: Props): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<ModalFormValues>();
  const [insuranceItems, setInsuranceItems] = useState<InsuranceItemPayload[]>(
    () => initial?.insurance?.items ?? DEFAULT_INSURANCE,
  );
  const [pitBrackets, setPitBrackets] = useState<PitBracketPayload[]>(
    () => initial?.pit?.brackets ?? DEFAULT_BRACKETS,
  );

  const handleOk = async (): Promise<void> => {
    const values = await form.validateFields();
    onSave(
      buildPayload({
        tableType,
        values,
        insuranceItems,
        pitBrackets,
        version: initial?.version,
      }),
    );
  };

  return (
    <Modal
      open={open}
      destroyOnHidden
      width={720}
      confirmLoading={saving}
      title={initial ? t('payroll.taxTables.editTable') : t('payroll.taxTables.addTable')}
      okText={t('common.save')}
      cancelText={t('common.cancel')}
      onCancel={onCancel}
      onOk={() => {
        void handleOk();
      }}
    >
      {open && (
        <TaxTableModalBody
          key={`${tableType}-${initial?.id ?? 'new'}`}
          form={form}
          tableType={tableType}
          initial={initial}
          error={error}
          insuranceItems={insuranceItems}
          pitBrackets={pitBrackets}
          onInsuranceChange={setInsuranceItems}
          onPitChange={setPitBrackets}
        />
      )}
    </Modal>
  );
}
