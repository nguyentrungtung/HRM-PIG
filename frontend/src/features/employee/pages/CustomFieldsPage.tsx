import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons';
import { Alert, Button, Empty, Popconfirm, Skeleton, Space, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { IconButton } from '../../../shared/ui/IconButton';
import { useNotify } from '../../../shared/ui/useNotify';
import { useWorkingCompany } from '../../workspace';
import { errorKey } from '../api/errors';
import { useCustomFields, useHideCustomField, type CustomField } from '../api/useCustomFields';
import { CustomFieldForm } from '../components/CustomFieldForm';

function columns(
  t: TFunction,
  onEdit: (f: CustomField) => void,
  onHide: (f: CustomField) => void,
): ColumnsType<CustomField> {
  return [
    { title: t('employee.custom.name'), dataIndex: 'name', key: 'name' },
    {
      title: t('employee.custom.type'),
      dataIndex: 'type',
      key: 'type',
      render: (value: CustomField['type']) => t(`employee.custom.types.${value}`),
    },
    {
      title: t('employee.custom.options'),
      key: 'options',
      render: (_, f) => f.options.join(', '),
    },
    {
      title: t('employee.custom.required'),
      key: 'required',
      render: (_, f) => (f.required ? <Tag color="orange">{t('employee.custom.yes')}</Tag> : null),
    },
    { title: t('employee.custom.position'), dataIndex: 'position', key: 'position' },
    {
      title: '',
      key: 'actions',
      align: 'right',
      render: (_, f) => (
        <Space size={0}>
          <IconButton
            label={t('employee.custom.edit')}
            icon={<EditOutlined />}
            onClick={() => {
              onEdit(f);
            }}
          />
          <Popconfirm
            title={t('employee.custom.hideConfirm')}
            okText={t('employee.custom.hide')}
            cancelText={t('employee.form.cancel')}
            onConfirm={() => {
              onHide(f);
            }}
          >
            <Button
              type="text"
              danger
              icon={<DeleteOutlined />}
              aria-label={t('employee.custom.hide')}
              title={t('employee.custom.hide')}
            />
          </Popconfirm>
        </Space>
      ),
    },
  ];
}

/** Hides a field after confirmation; reports the outcome. */
function useHide(): (f: CustomField) => void {
  const notify = useNotify();
  const hide = useHideCustomField();
  return (f) => {
    hide.mutate(f.id, {
      onSuccess: () => {
        notify.success('employee.custom.hidden');
      },
      onError: (error) => {
        notify.error(errorKey(error));
      },
    });
  };
}

/** Custom fields of the working company's employee records (US-03, FR-04; needs EMPLOYEES:UPDATE). */
export function CustomFieldsPage(): ReactElement {
  const { t } = useTranslation();
  const { companyId, isPending } = useWorkingCompany();
  const fields = useCustomFields(companyId);
  const onHide = useHide();
  const [editing, setEditing] = useState<CustomField | 'new' | null>(null);
  if (isPending) {
    return <Skeleton active />;
  }
  if (!companyId) {
    return <Empty />;
  }
  return (
    <section>
      <div className="mb-2 flex items-center justify-between gap-2">
        <h1 className="text-xl font-semibold">{t('employee.custom.title')}</h1>
        <Button
          type="primary"
          icon={<PlusOutlined />}
          onClick={() => {
            setEditing('new');
          }}
        >
          {t('employee.custom.add')}
        </Button>
      </div>
      <p className="mb-4 text-sm text-text-muted">{t('employee.custom.hint')}</p>
      {fields.error ? (
        <Alert type="error" showIcon title={t(errorKey(fields.error))} />
      ) : (
        <Table<CustomField>
          rowKey="id"
          size="middle"
          loading={fields.isPending}
          dataSource={fields.data ?? []}
          columns={columns(t, setEditing, onHide)}
          pagination={false}
          locale={{ emptyText: t('employee.custom.empty') }}
        />
      )}
      {editing && (
        <CustomFieldForm
          key={companyId}
          companyId={companyId}
          field={editing === 'new' ? undefined : editing}
          onClose={() => {
            setEditing(null);
          }}
        />
      )}
    </section>
  );
}
