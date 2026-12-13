import { DatePicker, Form, Input, Modal, Select } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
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

interface Values {
  number: string;
  type: ContractType;
  startDate?: Dayjs;
  endDate?: Dayjs;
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
    startDate: values.startDate ? values.startDate.format(ISO) : '',
    endDate: values.type === 'INDEFINITE' || !values.endDate ? null : values.endDate.format(ISO),
    scanDocumentId: values.scanDocumentId ?? null,
    note: values.note?.trim() ? values.note.trim() : null,
    version: version ?? null,
  };
}

/** Add or change a labour contract (US-07, BR-06). */
export function ContractForm({ employeeId, contract, canViewDocs, onClose }: Props): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<Values>();
  const save = useSaveContract(employeeId);
  const documents = useEmployeeDocuments(canViewDocs ? employeeId : undefined);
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
                name: e.field as keyof Values,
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
        initialValues={
          contract
            ? {
                number: contract.number,
                type: contract.type,
                startDate: dayjs(contract.startDate),
                endDate: contract.endDate ? dayjs(contract.endDate) : undefined,
                scanDocumentId: contract.scanDocumentId ?? undefined,
                note: contract.note ?? undefined,
              }
            : { type: 'FIXED_TERM' }
        }
      >
        <Form.Item
          name="number"
          label={t('employee.contracts.number')}
          rules={[{ required: true, whitespace: true, message: t('employee.form.required') }]}
        >
          <Input maxLength={50} />
        </Form.Item>
        <Form.Item name="type" label={t('employee.contracts.type')} rules={[{ required: true }]}>
          <Select
            options={CONTRACT_TYPES.map((value) => ({
              value,
              label: t(`employee.contracts.types.${value}`),
            }))}
          />
        </Form.Item>
        <Form.Item
          name="startDate"
          label={t('employee.contracts.startDate')}
          rules={[{ required: true, message: t('employee.form.required') }]}
        >
          <DatePicker className="w-full" format={DATE_FORMAT} />
        </Form.Item>
        <Form.Item
          name="endDate"
          label={t('employee.contracts.endDate')}
          dependencies={['type', 'startDate']}
          rules={[
            ({ getFieldValue }) => ({
              validator: (_, value: Dayjs | undefined) => {
                const start = getFieldValue('startDate') as Dayjs | undefined;
                if (getFieldValue('type') === 'INDEFINITE') {
                  return Promise.resolve();
                }
                if (!value) {
                  return Promise.reject(new Error(t('employee.contracts.invalid.endDate')));
                }
                if (start && !value.isAfter(start, 'day')) {
                  return Promise.reject(new Error(t('employee.contracts.invalid.endAfterStart')));
                }
                return Promise.resolve();
              },
            }),
          ]}
        >
          <DatePicker className="w-full" format={DATE_FORMAT} disabled={type === 'INDEFINITE'} />
        </Form.Item>
        {canViewDocs && (
          <Form.Item name="scanDocumentId" label={t('employee.contracts.scan')}>
            <Select
              allowClear
              loading={documents.isLoading}
              options={(documents.data ?? [])
                .filter((d) => d.canAccess)
                .map((d) => ({ value: d.id, label: `${d.docTypeName} · ${d.originalName}` }))}
            />
          </Form.Item>
        )}
        <Form.Item name="note" label={t('employee.contracts.note')}>
          <Input.TextArea maxLength={1000} rows={2} />
        </Form.Item>
      </Form>
    </Modal>
  );
}
