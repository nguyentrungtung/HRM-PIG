import { Button, Checkbox, Form, Input, Modal, Popconfirm, Space, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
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
}

function buildColumns(
  t: TFunction,
  onToggle: (row: DocumentType) => void,
  onDelete: (id: string) => void,
): ColumnsType<DocumentType> {
  return [
    { title: t('document.types.code'), dataIndex: 'code', key: 'code' },
    { title: t('document.types.name'), dataIndex: 'name', key: 'name' },
    {
      title: t('document.types.sensitive'),
      dataIndex: 'sensitive',
      key: 'sensitive',
      render: (v: boolean) => (v ? <Tag color="red">{t('document.types.sensitive')}</Tag> : '—'),
    },
    {
      title: t('document.types.requiresExpiry'),
      dataIndex: 'requiresExpiry',
      key: 'requiresExpiry',
      render: (v: boolean) =>
        v ? <Tag color="blue">{t('document.types.requiresExpiry')}</Tag> : '—',
    },
    {
      title: t('document.columns.status'),
      key: 'active',
      render: (_, row) => (
        <Button
          size="small"
          onClick={() => {
            onToggle(row);
          }}
        >
          {row.active ? t('document.types.active') : t('document.upload.cancel')}
        </Button>
      ),
    },
    {
      key: 'actions',
      render: (_, row) => (
        <Popconfirm
          title={t('document.list.deleteConfirm', { name: row.name })}
          onConfirm={() => {
            onDelete(row.id);
          }}
        >
          <Button size="small" danger>
            {t('document.list.delete')}
          </Button>
        </Popconfirm>
      ),
    },
  ];
}

function AddTypeForm(props: {
  loading: boolean;
  onCreate: (values: TypeFormValues) => void;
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
        props.onCreate(values);
        form.resetFields();
      }}
    >
      <Form.Item name="code" rules={[{ required: true }]}>
        <Input placeholder={t('document.types.code')} />
      </Form.Item>
      <Form.Item name="name" rules={[{ required: true }]}>
        <Input placeholder={t('document.types.name')} />
      </Form.Item>
      <Form.Item name="sensitive" valuePropName="checked">
        <Checkbox>{t('document.types.sensitive')}</Checkbox>
      </Form.Item>
      <Form.Item name="requiresExpiry" valuePropName="checked">
        <Checkbox>{t('document.types.requiresExpiry')}</Checkbox>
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
  const notify = useNotify();
  const [adding, setAdding] = useState(false);
  const list = useDocumentTypes(companyId, true);
  const create = useCreateDocumentType(companyId);
  const update = useUpdateDocumentType();
  const remove = useDeleteDocumentType();

  const toggleRow = (row: DocumentType): void => {
    void update.mutateAsync({ id: row.id, body: { ...row, active: !row.active } }).then(() => {
      notify.success('document.done.typeSaved');
    });
  };
  const deleteRow = (id: string): void => {
    void remove.mutateAsync(id).then(() => {
      notify.success('document.done.typeDeleted');
    });
  };
  const createRow = (values: TypeFormValues): void => {
    void create
      .mutateAsync({
        code: values.code,
        name: values.name,
        sensitive: values.sensitive ?? false,
        requiresExpiry: values.requiresExpiry ?? false,
      })
      .then(() => {
        notify.success('document.done.typeSaved');
        setAdding(false);
      });
  };
  const error = list.error ?? create.error ?? update.error ?? remove.error;
  return { adding, setAdding, list, create, toggleRow, deleteRow, createRow, error };
}

export function DocumentTypesModal({ companyId, open, onClose }: Props): ReactElement {
  const { t } = useTranslation();
  const { adding, setAdding, list, create, toggleRow, deleteRow, createRow, error } =
    useDocumentTypeActions(companyId);

  return (
    <Modal
      open={open}
      title={t('document.types.title')}
      footer={null}
      width={780}
      onCancel={onClose}
    >
      <ErrorAlert error={error} />
      <div className="mb-3 flex justify-end">
        <Button
          type="primary"
          onClick={() => {
            setAdding((prev) => !prev);
          }}
        >
          {t('document.types.add')}
        </Button>
      </div>
      {adding && (
        <AddTypeForm
          loading={create.isPending}
          onCreate={createRow}
          onCancel={() => {
            setAdding(false);
          }}
        />
      )}
      <Table
        rowKey="id"
        loading={list.isLoading}
        dataSource={list.data ?? []}
        columns={buildColumns(t, toggleRow, deleteRow)}
        pagination={false}
        locale={{ emptyText: t('document.types.empty') }}
      />
    </Modal>
  );
}
