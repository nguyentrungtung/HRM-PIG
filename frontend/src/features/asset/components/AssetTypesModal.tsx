import { Button, Form, Input, Modal, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { useAssetTypes, useSaveAssetType, type AssetType } from '../api/useAssets';
import { ErrorAlert } from './ErrorAlert';

interface Props {
  companyId: string;
  open: boolean;
  onClose: () => void;
}

interface TypeValues {
  name: string;
  codePrefix: string;
}

function buildColumns(
  t: TFunction,
  busy: boolean,
  onToggle: (row: AssetType) => void,
): ColumnsType<AssetType> {
  const toggleLabel = (row: AssetType): string =>
    row.active ? t('asset.types.deactivate') : t('asset.types.activate');
  return [
    { title: t('asset.columns.prefix'), dataIndex: 'codePrefix', key: 'codePrefix' },
    {
      title: t('asset.columns.name'),
      key: 'name',
      render: (_, row) => (
        <span>
          {row.name} {!row.active && <Tag>{t('asset.types.inactive')}</Tag>}
        </span>
      ),
    },
    {
      key: 'toggle',
      render: (_, row) => (
        <Button
          size="small"
          disabled={busy}
          aria-label={`${toggleLabel(row)} ${row.name}`}
          onClick={() => {
            onToggle(row);
          }}
        >
          {toggleLabel(row)}
        </Button>
      ),
    },
  ];
}

function AddTypeForm(props: {
  loading: boolean;
  onAdd: (values: TypeValues) => Promise<unknown>;
}): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<TypeValues>();
  return (
    <Form
      form={form}
      layout="inline"
      className="mb-4 flex flex-wrap gap-2"
      onFinish={(values) => {
        void props
          .onAdd(values)
          .then(() => {
            form.resetFields();
          })
          .catch(() => undefined);
      }}
    >
      <Form.Item name="name" rules={[{ required: true, max: 100 }]}>
        <Input aria-label={t('asset.columns.name')} placeholder={t('asset.columns.name')} />
      </Form.Item>
      <Form.Item
        name="codePrefix"
        normalize={(v: string) => v.toUpperCase()}
        rules={[
          { required: true, pattern: /^[A-Z0-9]{2,6}$/, message: t('asset.types.prefixHint') },
        ]}
      >
        <Input
          aria-label={t('asset.columns.prefix')}
          placeholder={t('asset.columns.prefix')}
          maxLength={6}
        />
      </Form.Item>
      <Button type="primary" htmlType="submit" loading={props.loading}>
        {t('asset.types.add')}
      </Button>
    </Form>
  );
}

/** Lists the company's asset types; adds one, or turns one on or off (a type is never deleted). */
export function AssetTypesModal({ companyId, open, onClose }: Props): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const types = useAssetTypes(companyId, true);
  const save = useSaveAssetType(companyId);

  const saveType = (id: string | undefined, body: TypeValues & { active?: boolean }) =>
    save.mutateAsync({ id, body }).then(() => {
      notify.success('asset.done.typeSaved');
    });
  const toggle = (row: AssetType): void => {
    void saveType(row.id, {
      name: row.name,
      codePrefix: row.codePrefix,
      active: !row.active,
    }).catch(() => undefined);
  };

  return (
    <Modal open={open} title={t('asset.types.title')} footer={null} onCancel={onClose} width={640}>
      <ErrorAlert error={save.error ?? types.error} />
      <AddTypeForm loading={save.isPending} onAdd={(values) => saveType(undefined, values)} />
      <Table
        rowKey="id"
        size="small"
        loading={types.isLoading}
        dataSource={types.data ?? []}
        columns={buildColumns(t, save.isPending, toggle)}
        pagination={false}
      />
    </Modal>
  );
}
