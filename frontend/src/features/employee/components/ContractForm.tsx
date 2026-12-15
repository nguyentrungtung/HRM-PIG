import { DatePicker, Form, Input, Modal, Select, type FormRule } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import type { TFunction } from 'i18next';
import { type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { richTextMax } from '../../../shared/ui/formRules';
import { RichTextInput } from '../../../shared/ui/RichTextInput';
import { useNotify } from '../../../shared/ui/useNotify';
import { useEmployeeDocuments } from '../../document';
import { errorKey, fieldErrors } from '../api/errors';
import {
  CONTRACT_TYPES,
  useSaveContract,
  type Contract,
  type ContractRequest,
  type ContractType,
} from '../api/useContracts';

const DATE_FORMAT = 'DD/MM/YYYY';
const ISO = 'YYYY-MM-DD';
/** Most visible characters of the note (formatted text, TASK-062). */
const NOTE_MAX = 1000;
/** Server field errors shown on the period range picker. */
const PERIOD_FIELDS = new Set(['startDate', 'endDate']);

/** Start and (open) end of the contract, picked as one range (TASK-065). */
type Period = [Dayjs | null, Dayjs | null];

interface Values {
  number: string;
  type: ContractType;
  period?: Period;
  scanDocumentId?: string;
  note?: string;
}

interface Props {
  employeeId: string;
  /** The contract to change; undefined adds one. */
  contract?: Contract;
  canViewDocs: boolean;
  onClose: () => void;
}

function toRequest(values: Values, version: number | undefined): ContractRequest {
  return {
    number: values.number.trim(),
    type: values.type,
    startDate: values.period?.[0] ? values.period[0].format(ISO) : '',
    endDate:
      values.type === 'INDEFINITE' || !values.period?.[1] ? null : values.period[1].format(ISO),
    scanDocumentId: values.scanDocumentId ?? null,
    note: values.note ?? null,
    version: version ?? null,
  };
}

function toValues(contract: Contract | undefined): Partial<Values> {
  if (!contract) {
    return { type: 'FIXED_TERM' };
  }
  return {
    number: contract.number,
    type: contract.type,
    period: [dayjs(contract.startDate), contract.endDate ? dayjs(contract.endDate) : null],
    scanDocumentId: contract.scanDocumentId ?? undefined,
    note: contract.note ?? undefined,
  };
}

/**
 * BR-06: every contract has a start; probation and fixed-term contracts end after they start,
 * indefinite ones have no end.
 */
function periodRule(t: TFunction): FormRule {
  return ({ getFieldValue }) => ({
    validator: (_, period: Period | null | undefined) => {
      const [start, value] = period ?? [null, null];
      if (!start) {
        return Promise.reject(new Error(t('employee.form.required')));
      }
      if (getFieldValue('type') === 'INDEFINITE') {
        return Promise.resolve();
      }
      if (!value) {
        return Promise.reject(new Error(t('employee.contracts.invalid.endDate')));
      }
      if (!value.isAfter(start, 'day')) {
        return Promise.reject(new Error(t('employee.contracts.invalid.endAfterStart')));
      }
      return Promise.resolve();
    },
  });
}

/** Picks one of the employee's stored documents as the contract scan. */
function ScanField({ employeeId }: { employeeId: string }): ReactElement {
  const { t } = useTranslation();
  const documents = useEmployeeDocuments(employeeId);
  return (
    <Form.Item
      name="scanDocumentId"
      label={t('employee.contracts.scan')}
      tooltip={t('employee.contracts.scanHint')}
    >
      <Select
        allowClear
        loading={documents.isLoading}
        options={(documents.data ?? [])
          .filter((d) => d.canAccess)
          .map((d) => ({ value: d.id, label: `${d.docTypeName} · ${d.originalName}` }))}
      />
    </Form.Item>
  );
}

/** Inputs of the contract form; the end date follows the type (BR-06). */
function ContractFields(props: {
  canViewDocs: boolean;
  employeeId: string;
  type: ContractType | undefined;
}): ReactElement {
  const { t } = useTranslation();
  const { canViewDocs, type } = props;
  return (
    <>
      <Form.Item
        name="number"
        label={t('employee.contracts.number')}
        tooltip={t('employee.contracts.numberHint')}
        rules={[
          { required: true, whitespace: true, message: t('employee.form.required') },
          { max: 50 },
        ]}
      >
        <Input maxLength={50} />
      </Form.Item>
      <Form.Item
        name="type"
        label={t('employee.contracts.type')}
        tooltip={t('employee.contracts.typeHint')}
        rules={[{ required: true }]}
      >
        <Select
          options={CONTRACT_TYPES.map((value) => ({
            value,
            label: t(`employee.contracts.types.${value}`),
          }))}
        />
      </Form.Item>
      <Form.Item
        name="period"
        label={t('employee.contracts.period')}
        tooltip={t('employee.contracts.periodHint')}
        required
        dependencies={['type']}
        rules={[periodRule(t)]}
      >
        <DatePicker.RangePicker
          className="w-full"
          format={DATE_FORMAT}
          allowEmpty={[false, true]}
          disabled={[false, type === 'INDEFINITE']}
          placeholder={[t('employee.contracts.startDate'), t('employee.contracts.endDate')]}
        />
      </Form.Item>
      {canViewDocs && <ScanField employeeId={props.employeeId} />}
      <Form.Item
        name="note"
        label={t('employee.contracts.note')}
        rules={[richTextMax(NOTE_MAX, t)]}
      >
        <RichTextInput max={NOTE_MAX} ariaLabel={t('employee.contracts.note')} />
      </Form.Item>
    </>
  );
}

/** Add or change a labour contract (US-07, BR-06). */
export function ContractForm({ employeeId, contract, canViewDocs, onClose }: Props): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<Values>();
  const save = useSaveContract(employeeId);
  const type = Form.useWatch('type', form);

  const submit = (values: Values): void => {
    save.mutate(
      { id: contract?.id, body: toRequest(values, contract?.version) },
      {
        onSuccess: () => {
          notify.success('employee.contracts.saved');
          onClose();
        },
        onError: (error) => {
          const fields = fieldErrors(error);
          if (fields.length > 0) {
            form.setFields(
              fields.map((e) => ({
                name: (PERIOD_FIELDS.has(e.field) ? 'period' : e.field) as keyof Values,
                errors: [t(`employee.contracts.invalid.${e.field}`, { defaultValue: e.message })],
              })),
            );
            return;
          }
          notify.error(errorKey(error));
        },
      },
    );
  };

  return (
    <Modal
      open
      title={t(contract ? 'employee.contracts.editTitle' : 'employee.contracts.addTitle')}
      okText={t('employee.form.save')}
      cancelText={t('employee.form.cancel')}
      confirmLoading={save.isPending}
      onOk={() => {
        form.submit();
      }}
      onCancel={onClose}
      destroyOnHidden
    >
      <Form<Values>
        form={form}
        layout="vertical"
        onFinish={submit}
        initialValues={toValues(contract)}
        onValuesChange={(changed: Partial<Values>) => {
          // an indefinite contract has no end date: clear the disabled end input too
          if (changed.type === 'INDEFINITE') {
            const period = form.getFieldValue('period') as Period | undefined;
            form.setFieldValue('period', [period?.[0] ?? null, null]);
          }
        }}
      >
        <ContractFields canViewDocs={canViewDocs} employeeId={employeeId} type={type} />
      </Form>
    </Modal>
  );
}
