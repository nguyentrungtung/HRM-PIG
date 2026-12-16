import { Button, Checkbox, Form, Input, Modal, Space, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import {
  useCreateDocumentType,
  useDeleteDocumentType,
  useDocumentTypes,
  useUpdateDocumentType,
  type DocumentType,
} from '../api/useDocuments';
import { ErrorAlert } from './ErrorAlert';

interface Props {
  companyId: string;
  open: boolean;
  onClose: () => void;
}

interface TypeFormValues {
  code: string;
  name: string;
  sensitive?: boolean;
  requiresExpiry?: boolean;
  mandatory?: boolean;
}

function flagColumn(
  title: string,
  dataIndex: 'sensitive' | 'requiresExpiry' | 'mandatory',
  color: string,
  label: string,
): ColumnsType<DocumentType>[number] {
  return {
    title,
    dataIndex,
    key: dataIndex,
    render: (v: boolean | undefined) => (v ? <Tag color={color}>{label}</Tag> : '—'),
  };
}

function buildColumns(
  t: TFunction,
  busy: boolean,
  onToggle: (row: DocumentType) => void,
  onDelete: (row: DocumentType) => void,
): ColumnsType<DocumentType> {
  return [
    { title: t('document.types.code'), dataIndex: 'code', key: 'code' },
    { title: t('document.types.name'), dataIndex: 'name', key: 'name' },
    flagColumn(t('document.types.sensitive'), 'sensitive', 'red', t('document.types.sensitive')),
    flagColumn(
      t('document.types.requiresExpiry'),
      'requiresExpiry',
      'blue',
      t('document.types.requiresExpiry'),
    ),
    flagColumn(
      t('document.types.mandatory'),
      'mandatory',
      '#531dab',
      t('document.types.mandatory'),
    ),
    {
      title: t('document.columns.status'),
      key: 'active',
      render: (_, row) => (
        <Button
          size="small"
          disabled={busy}
          aria-label={`${t('document.columns.status')} ${row.name}`}
          onClick={() => {
            onToggle(row);
          }}
        >
          {row.active ? t('document.types.active') : t('document.types.inactive')}
        </Button>
      ),
    },
    {
      key: 'actions',
      render: (_, row) => (
        <Button
          size="small"
          danger
          disabled={busy}
          onClick={() => {
            onDelete(row);
          }}
        >
          {t('document.list.delete')}
        </Button>
      ),
    },
  ];
}

function AddTypeForm(props: {
  loading: boolean;
  onCreate: (values: TypeFormValues) => Promise<void>;
  onCancel: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<TypeFormValues>();
  return (
    <Form
      form={form}
      layout="inline"
      className="mb-4 flex flex-wrap gap-2"
      onFinish={(values) => {
        void props
          .onCreate(values)
          .then(() => {
            form.resetFields();
          })
          .catch(() => undefined);
      }}
    >
      <Form.Item name="code" rules={[{ required: true, whitespace: true }, { max: 64 }]}>
        <Input
          aria-label={t('document.types.code')}
          placeholder={t('document.types.code')}
          maxLength={64}
        />
      </Form.Item>
      <Form.Item name="name" rules={[{ required: true, whitespace: true }, { max: 200 }]}>
        <Input
          aria-label={t('document.types.name')}
          placeholder={t('document.types.name')}
          maxLength={200}
        />
      </Form.Item>
      <Form.Item name="sensitive" valuePropName="checked">
        <Checkbox>{t('document.types.sensitive')}</Checkbox>
      </Form.Item>
      <Form.Item name="requiresExpiry" valuePropName="checked">
        <Checkbox>{t('document.types.requiresExpiry')}</Checkbox>
      </Form.Item>
      <Form.Item name="mandatory" valuePropName="checked">
        <Checkbox>{t('document.types.mandatory')}</Checkbox>
      </Form.Item>
      <Space>
        <Button type="primary" htmlType="submit" loading={props.loading}>
          {t('document.types.save')}
        </Button>
        <Button onClick={props.onCancel}>{t('document.upload.cancel')}</Button>
      </Space>
    </Form>
  );
}

function useDocumentTypeActions(companyId: string) {
  const { t } = useTranslation();
  const notify = useNotify();
  const confirm = useConfirm();
  const [adding, setAdding] = useState(false);
  const list = useDocumentTypes(companyId, true);
  const create = useCreateDocumentType(companyId);
  const update = useUpdateDocumentType();
  const remove = useDeleteDocumentType();

  const toggleRow = (row: DocumentType): void => {
    void update
      .mutateAsync({ id: row.id, body: { ...row, active: !row.active } })
      .then(() => {
        notify.success('document.done.typeSaved');
      })
      .catch(() => undefined);
  };
  const deleteRow = (row: DocumentType): void => {
    confirm({
      title: t('document.list.deleteConfirm', { name: row.name }),
      description: t('document.types.title'),
      confirmText: t('document.list.delete'),
      onConfirm: async () => {
        await remove.mutateAsync(row.id);
        notify.success('document.done.typeDeleted');
      },
    });
  };
  const createRow = async (values: TypeFormValues): Promise<void> => {
    await create.mutateAsync({
      code: values.code,
      name: values.name,
      sensitive: values.sensitive ?? false,
      requiresExpiry: values.requiresExpiry ?? false,
      mandatory: values.mandatory ?? false,
    });
    notify.success('document.done.typeSaved');
    setAdding(false);
  };
  const busy = create.isPending || update.isPending || remove.isPending;
  const error = list.error ?? create.error ?? update.error ?? remove.error;
  return { adding, setAdding, list, create, busy, toggleRow, deleteRow, createRow, error };
}

export function DocumentTypesModal({ companyId, open, onClose }: Props): ReactElement {
  const { t } = useTranslation();
  const ctrl = useDocumentTypeActions(companyId);

  return (
    <Modal
      open={open}
      title={t('document.types.title')}
      footer={null}
      width={780}
      onCancel={onClose}
    >
      <ErrorAlert error={ctrl.error} />
      <div className="mb-3 flex justify-end">
        <Button
          type="primary"
          onClick={() => {
            ctrl.setAdding((prev) => !prev);
          }}
        >
          {t('document.types.add')}
        </Button>
      </div>
      {ctrl.adding && (
        <AddTypeForm
          loading={ctrl.create.isPending}
          onCreate={ctrl.createRow}
          onCancel={() => {
            ctrl.setAdding(false);
          }}
        />
      )}
      <Table
        rowKey="id"
        loading={ctrl.list.isLoading}
        dataSource={ctrl.list.data ?? []}
        columns={buildColumns(t, ctrl.busy, ctrl.toggleRow, ctrl.deleteRow)}
        pagination={false}
        locale={{ emptyText: t('document.types.empty') }}
      />
    </Modal>
  );
}
