import { PlusOutlined } from '@ant-design/icons';
import {
  Button,
  Form,
  Input,
  InputNumber,
  Modal,
  Select,
  Space,
  Table,
  Tag,
  type FormInstance,
} from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { errorKey } from '../api/errors';
import {
  useDeleteImportMapping,
  useImportMappings,
  useSaveImportMapping,
  type ImportMapping,
  type ImportMappingRequest,
} from '../api/useAttendance';
import { ErrorAlert } from './ErrorAlert';

function SplitTimeFields({ t }: { t: TFunction }): ReactElement {
  return (
    <>
      <Form.Item
        name="dateColumn"
        label={t('attendance.mappings.dateColumn')}
        tooltip={t('attendance.mappings.columnHint')}
        rules={[{ required: true, whitespace: true }, { max: 100 }]}
      >
        <Input maxLength={100} />
      </Form.Item>
      <Form.Item
        name="timeColumn"
        label={t('attendance.mappings.timeColumn')}
        tooltip={t('attendance.mappings.columnHint')}
        rules={[{ required: true, whitespace: true }, { max: 100 }]}
      >
        <Input maxLength={100} />
      </Form.Item>
      <Form.Item
        name="dateFormat"
        label={t('attendance.mappings.dateFormat')}
        tooltip={t('attendance.mappings.formatHint')}
        rules={[{ max: 60 }]}
      >
        <Input placeholder="dd/MM/yyyy" maxLength={60} />
      </Form.Item>
      <Form.Item
        name="timeFormat"
        label={t('attendance.mappings.timeFormat')}
        tooltip={t('attendance.mappings.formatHint')}
        rules={[{ max: 60 }]}
      >
        <Input placeholder="HH:mm" maxLength={60} />
      </Form.Item>
    </>
  );
}

function SingleTimeFields({ t }: { t: TFunction }): ReactElement {
  return (
    <>
      <Form.Item
        name="datetimeColumn"
        label={t('attendance.mappings.datetimeColumn')}
        tooltip={t('attendance.mappings.columnHint')}
        rules={[{ required: true, whitespace: true }, { max: 100 }]}
      >
        <Input maxLength={100} />
      </Form.Item>
      <Form.Item
        name="datetimeFormat"
        label={t('attendance.mappings.datetimeFormat')}
        tooltip={t('attendance.mappings.formatHint')}
        rules={[{ max: 60 }]}
      >
        <Input placeholder="yyyy-MM-dd HH:mm:ss" maxLength={60} />
      </Form.Item>
    </>
  );
}

function MappingFormFields({
  form,
  t,
}: {
  form: FormInstance<ImportMappingRequest>;
  t: TFunction;
}): ReactElement {
  const timeMode = Form.useWatch('timeMode', form);
  return (
    <>
      <Form.Item
        name="name"
        label={t('attendance.mappings.name')}
        rules={[{ required: true, whitespace: true }, { max: 120 }]}
      >
        <Input maxLength={120} />
      </Form.Item>
      <Form.Item
        name="attendanceCodeColumn"
        label={t('attendance.mappings.codeColumn')}
        tooltip={t('attendance.mappings.columnHint')}
        rules={[{ required: true, whitespace: true }, { max: 100 }]}
      >
        <Input maxLength={100} />
      </Form.Item>
      <Form.Item
        name="timeMode"
        label={t('attendance.mappings.timeMode')}
        tooltip={t('attendance.mappings.timeModeHint')}
        rules={[{ required: true }]}
      >
        <Select
          options={[
            { value: 'SINGLE', label: t('attendance.mappings.modeSingle') },
            { value: 'SPLIT', label: t('attendance.mappings.modeSplit') },
          ]}
        />
      </Form.Item>
      {timeMode === 'SPLIT' ? <SplitTimeFields t={t} /> : <SingleTimeFields t={t} />}
      <Form.Item
        name="headerRow"
        label={t('attendance.mappings.headerRow')}
        tooltip={t('attendance.mappings.headerRowHint')}
      >
        <InputNumber min={1} precision={0} className="w-full" />
      </Form.Item>
    </>
  );
}

function mappingColumns(
  t: TFunction,
  busyId: string | null,
  onEdit: (row: ImportMapping) => void,
  onDelete: (row: ImportMapping) => void,
): ColumnsType<ImportMapping> {
  return [
    { title: t('attendance.mappings.name'), dataIndex: 'name', key: 'name' },
    {
      title: t('attendance.mappings.codeColumn'),
      dataIndex: 'attendanceCodeColumn',
      key: 'attendanceCodeColumn',
    },
    {
      title: t('attendance.mappings.timeMode'),
      dataIndex: 'timeMode',
      key: 'timeMode',
      render: (m: string) => <Tag>{m}</Tag>,
    },
    {
      title: t('attendance.mappings.headerRow'),
      dataIndex: 'headerRow',
      key: 'headerRow',
      width: 110,
    },
    {
      title: t('attendance.mappings.actions'),
      key: 'actions',
      width: 150,
      render: (_, row) => (
        <Space size={4}>
          <Button
            size="small"
            onClick={() => {
              onEdit(row);
            }}
          >
            {t('attendance.mappings.edit')}
          </Button>
          <Button
            size="small"
            danger
            loading={busyId === row.id}
            onClick={() => {
              onDelete(row);
            }}
          >
            {t('attendance.mappings.delete')}
          </Button>
        </Space>
      ),
    },
  ];
}

function toFormValues(row: ImportMapping | null): ImportMappingRequest {
  if (!row) {
    return {
      name: '',
      attendanceCodeColumn: 'Mã CC',
      timeMode: 'SINGLE',
      datetimeColumn: 'Thời gian',
      datetimeFormat: 'yyyy-MM-dd HH:mm:ss',
      dateFormat: 'dd/MM/yyyy',
      timeFormat: 'HH:mm',
      headerRow: 1,
    };
  }
  return {
    name: row.name,
    attendanceCodeColumn: row.attendanceCodeColumn,
    timeMode: row.timeMode,
    datetimeColumn: row.datetimeColumn ?? undefined,
    datetimeFormat: row.datetimeFormat ?? undefined,
    dateColumn: row.dateColumn ?? undefined,
    timeColumn: row.timeColumn ?? undefined,
    dateFormat: row.dateFormat ?? undefined,
    timeFormat: row.timeFormat ?? undefined,
    headerRow: row.headerRow,
  };
}

function useMappingCrud(companyId: string) {
  const { t } = useTranslation();
  const notify = useNotify();
  const confirm = useConfirm();
  const save = useSaveImportMapping();
  const remove = useDeleteImportMapping();
  const [busyId, setBusyId] = useState<string | null>(null);

  async function saveMapping(
    values: ImportMappingRequest,
    editing: ImportMapping | null,
    onDone: () => void,
  ): Promise<void> {
    if (save.isPending) {
      return;
    }
    try {
      await save.mutateAsync({
        companyId,
        id: editing?.id,
        body: { ...values, version: editing?.version ?? null },
      });
      notify.success('attendance.done.mapping');
      onDone();
    } catch (err) {
      notify.error(errorKey(err as Error));
    }
  }

  function deleteMapping(row: ImportMapping): void {
    if (busyId) {
      return;
    }
    confirm({
      title: t('attendance.mappings.deleteConfirm', { name: row.name }),
      description: t('attendance.mappings.deleteDescription'),
      confirmText: t('attendance.mappings.delete'),
      onConfirm: async () => {
        setBusyId(row.id);
        try {
          await remove.mutateAsync(row.id);
          notify.success('attendance.done.deleteMapping');
        } catch (err) {
          notify.error(errorKey(err as Error));
        } finally {
          setBusyId(null);
        }
      },
    });
  }

  return {
    busyId,
    saving: save.isPending,
    error: save.error ?? remove.error,
    saveMapping,
    deleteMapping,
  };
}

function MappingModal({
  open,
  editing,
  saving,
  form,
  t,
  onCancel,
  onFinish,
}: {
  open: boolean;
  editing: ImportMapping | null;
  saving: boolean;
  form: FormInstance<ImportMappingRequest>;
  t: TFunction;
  onCancel: () => void;
  onFinish: (v: ImportMappingRequest) => void;
}): ReactElement {
  return (
    <Modal
      open={open}
      title={t(editing ? 'attendance.mappings.edit' : 'attendance.mappings.add')}
      onCancel={onCancel}
      onOk={() => {
        form.submit();
      }}
      okText={t('attendance.mappings.save')}
      confirmLoading={saving}
    >
      <Form form={form} layout="vertical" onFinish={onFinish}>
        <MappingFormFields form={form} t={t} />
      </Form>
    </Modal>
  );
}

/** CRUD tab for timekeeper column-mapping templates (US-21). */
export function MappingsTab({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  const list = useImportMappings(companyId);
  const crud = useMappingCrud(companyId);
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState<ImportMapping | null>(null);
  const [form] = Form.useForm<ImportMappingRequest>();

  function openModal(row: ImportMapping | null): void {
    setEditing(row);
    form.setFieldsValue(toFormValues(row));
    setOpen(true);
  }

  return (
    <>
      <div className="mb-3 flex justify-end">
        <Button
          type="primary"
          icon={<PlusOutlined />}
          onClick={() => {
            openModal(null);
          }}
        >
          {t('attendance.mappings.add')}
        </Button>
      </div>
      <ErrorAlert error={list.error ?? crud.error} />
      <Table
        rowKey="id"
        size="small"
        loading={list.isLoading}
        dataSource={list.data ?? []}
        columns={mappingColumns(t, crud.busyId, openModal, crud.deleteMapping)}
        pagination={false}
      />
      <MappingModal
        open={open}
        editing={editing}
        saving={crud.saving}
        form={form}
        t={t}
        onCancel={() => {
          setOpen(false);
        }}
        onFinish={(v) => {
          void crud.saveMapping(v, editing, () => {
            setOpen(false);
          });
        }}
      />
    </>
  );
}
