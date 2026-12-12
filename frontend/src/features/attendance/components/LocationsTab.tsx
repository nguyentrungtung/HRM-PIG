import { PlusOutlined } from '@ant-design/icons';
import { Button, Form, Input, InputNumber, Modal, Space, Table, Tag, TreeSelect, type FormInstance } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useMemo, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { buildTree, useUnits } from '../../organization';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { errorKey } from '../api/errors';
import { ErrorAlert } from './ErrorAlert';
import {
  useAttendanceLocations,
  useDeleteAttendanceLocation,
  useUpsertAttendanceLocation,
  type AttendanceLocation,
} from '../api/useAttendance';

interface LocationFormValues {
  unitId: string;
  cidrsText: string;
  latitude?: number | null;
  longitude?: number | null;
  radiusMeters?: number | null;
}

function formatGps(r: AttendanceLocation): string {
  if (r.latitude !== null && r.latitude !== undefined && r.longitude !== null && r.longitude !== undefined) {
    return `${String(r.latitude)}, ${String(r.longitude)} (${String(r.radiusMeters ?? 0)}m)`;
  }
  return '—';
}

interface LocationColumnOpts {
  t: TFunction;
  unitNames: ReadonlyMap<string, string>;
  busyId: string | null;
  onEdit: (row: AttendanceLocation) => void;
  onDelete: (row: AttendanceLocation) => void;
}

function locationColumns(opts: LocationColumnOpts): ColumnsType<AttendanceLocation> {
  return [
    {
      title: opts.t('attendance.locations.unit'),
      dataIndex: 'unitId',
      key: 'unitId',
      render: (id: string) => opts.unitNames.get(id) ?? id,
    },
    {
      title: opts.t('attendance.locations.cidrs'),
      dataIndex: 'allowedCidrs',
      key: 'allowedCidrs',
      render: (cidrs: string[]) => (
        <Space wrap size={[4, 4]}>
          {cidrs.map((c) => (
            <Tag key={c}>{c}</Tag>
          ))}
        </Space>
      ),
    },
    { title: opts.t('attendance.locations.gps'), key: 'gps', render: (_, r) => formatGps(r) },
    {
      title: opts.t('attendance.locations.actions'),
      key: 'actions',
      width: 150,
      render: (_, row) => (
        <Space size={4}>
          <Button size="small" onClick={() => { opts.onEdit(row); }}>
            {opts.t('attendance.locations.edit')}
          </Button>
          <Button
            size="small"
            danger
            loading={opts.busyId === row.id}
            onClick={() => { opts.onDelete(row); }}
          >
            {opts.t('attendance.locations.delete')}
          </Button>
        </Space>
      ),
    },
  ];
}

interface LocationModalProps {
  open: boolean;
  editing: AttendanceLocation | null;
  loading: boolean;
  form: FormInstance<LocationFormValues>;
  unitsData: ReturnType<typeof useUnits>['data'];
  t: TFunction;
  onCancel: () => void;
  onFinish: (values: LocationFormValues) => Promise<void>;
}

function LocationModal(p: LocationModalProps): ReactElement {
  return (
    <Modal
      open={p.open}
      title={p.t(p.editing ? 'attendance.locations.edit' : 'attendance.locations.add')}
      onCancel={p.onCancel}
      onOk={() => { p.form.submit(); }}
      okText={p.t('attendance.locations.save')}
      confirmLoading={p.loading}
    >
      <Form form={p.form} layout="vertical" onFinish={(v) => { void p.onFinish(v); }}>
        <Form.Item name="unitId" label={p.t('attendance.locations.unit')} rules={[{ required: true }]}>
          <TreeSelect
            disabled={p.editing !== null}
            treeDefaultExpandAll
            fieldNames={{ value: 'key', label: 'title' }}
            treeData={buildTree(p.unitsData ?? [])}
          />
        </Form.Item>
        <Form.Item name="cidrsText" label={p.t('attendance.locations.cidrs')}>
          <Input.TextArea rows={3} placeholder="10.0.0.0/8&#10;192.168.1.0/24" />
        </Form.Item>
        <Space className="w-full" size="middle">
          <Form.Item name="latitude" label={p.t('attendance.locations.latitude')}>
            <InputNumber min={-90} max={90} step={0.0001} className="w-full" />
          </Form.Item>
          <Form.Item name="longitude" label={p.t('attendance.locations.longitude')}>
            <InputNumber min={-180} max={180} step={0.0001} className="w-full" />
          </Form.Item>
          <Form.Item name="radiusMeters" label={p.t('attendance.locations.radiusMeters')}>
            <InputNumber min={10} max={10000} className="w-full" />
          </Form.Item>
        </Space>
      </Form>
    </Modal>
  );
}

function useLocationCrud(companyId: string, unitNames: ReadonlyMap<string, string>) {
  const { t } = useTranslation();
  const notify = useNotify();
  const confirm = useConfirm();
  const upsert = useUpsertAttendanceLocation();
  const remove = useDeleteAttendanceLocation();
  const [busyId, setBusyId] = useState<string | null>(null);

  async function saveLocation(
    values: LocationFormValues,
    editing: AttendanceLocation | null,
    onDone: () => void,
  ): Promise<void> {
    if (upsert.isPending) {
      return;
    }
    const allowedCidrs = (values.cidrsText || '').split(/[\n,]+/).map((s) => s.trim()).filter(Boolean);
    try {
      await upsert.mutateAsync({
        companyId,
        unitId: values.unitId,
        body: {
          allowedCidrs,
          latitude: values.latitude ?? null,
          longitude: values.longitude ?? null,
          radiusMeters: values.radiusMeters ?? null,
          version: editing?.version ?? null,
        },
      });
      notify.success('attendance.done.location');
      onDone();
    } catch (err) {
      notify.error(errorKey(err as Error));
    }
  }

  function deleteLocation(row: AttendanceLocation): void {
    if (busyId) {
      return;
    }
    confirm({
      title: t('attendance.locations.deleteConfirm', { name: unitNames.get(row.unitId) ?? row.unitId }),
      description: t('attendance.locations.deleteDescription'),
      confirmText: t('attendance.locations.delete'),
      onConfirm: async () => {
        setBusyId(row.id);
        try {
          await remove.mutateAsync(row.id);
          notify.success('attendance.done.deleteLocation');
        } catch (err) {
          notify.error(errorKey(err as Error));
        } finally {
          setBusyId(null);
        }
      },
    });
  }

  return { busyId, saving: upsert.isPending, error: upsert.error ?? remove.error, saveLocation, deleteLocation };
}

/** Configure allowed IP CIDRs and GPS geofence per unit/branch (US-20, BR-18). */
export function LocationsTab({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  const locations = useAttendanceLocations(companyId);
  const units = useUnits(companyId);
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState<AttendanceLocation | null>(null);
  const [form] = Form.useForm<LocationFormValues>();
  const unitNames = useMemo(() => new Map((units.data ?? []).map((u) => [u.id, u.name])), [units.data]);
  const crud = useLocationCrud(companyId, unitNames);

  function openModal(row: AttendanceLocation | null): void {
    setEditing(row);
    form.setFieldsValue(
      row
        ? {
            unitId: row.unitId,
            cidrsText: row.allowedCidrs.join('\n'),
            latitude: row.latitude ?? undefined,
            longitude: row.longitude ?? undefined,
            radiusMeters: row.radiusMeters ?? undefined,
          }
        : { unitId: undefined, cidrsText: '', latitude: undefined, longitude: undefined, radiusMeters: 200 },
    );
    setOpen(true);
  }

  return (
    <>
      <div className="mb-3 flex justify-end">
        <Button type="primary" icon={<PlusOutlined />} onClick={() => { openModal(null); }}>
          {t('attendance.locations.add')}
        </Button>
      </div>
      <ErrorAlert error={locations.error ?? crud.error} />
      <Table
        rowKey="id"
        size="small"
        loading={locations.isLoading}
        dataSource={locations.data ?? []}
        columns={locationColumns({ t, unitNames, busyId: crud.busyId, onEdit: openModal, onDelete: crud.deleteLocation })}
        pagination={false}
      />
      <LocationModal
        open={open}
        editing={editing}
        loading={crud.saving}
        form={form}
        unitsData={units.data}
        t={t}
        onCancel={() => { setOpen(false); }}
        onFinish={(v) => crud.saveLocation(v, editing, () => { setOpen(false); })}
      />
    </>
  );
}
