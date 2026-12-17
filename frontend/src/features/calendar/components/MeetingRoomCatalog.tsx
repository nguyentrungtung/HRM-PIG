import { PlusOutlined } from '@ant-design/icons';
import {
  Alert,
  Button,
  Form,
  Input,
  InputNumber,
  Modal,
  Popconfirm,
  Space,
  Switch,
  Table,
  Tag,
  type TableColumnsType,
} from 'antd';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import {
  meetingRoomErrorKey,
  useDeleteMeetingRoom,
  useMeetingRooms,
  useSaveMeetingRoom,
  type MeetingRoom,
  type MeetingRoomRequest,
} from '../api/useMeetingRoomApi';

interface RowActions {
  onEdit: (room: MeetingRoom) => void;
  onDelete: (room: MeetingRoom) => void;
}

function RowButtons({ room, onEdit, onDelete }: RowActions & { room: MeetingRoom }): ReactElement {
  const { t } = useTranslation();
  return (
    <Space>
      <Button
        size="small"
        onClick={() => {
          onEdit(room);
        }}
      >
        {t('meetingRoom.actions.edit')}
      </Button>
      <Popconfirm
        title={t('meetingRoom.deleteConfirm', { name: room.name })}
        okText={t('meetingRoom.actions.delete')}
        cancelText={t('common.cancel')}
        onConfirm={() => {
          onDelete(room);
        }}
      >
        <Button size="small" danger>
          {t('meetingRoom.actions.delete')}
        </Button>
      </Popconfirm>
    </Space>
  );
}

function columns(t: TFunction, actions: RowActions): TableColumnsType<MeetingRoom> {
  return [
    { title: t('meetingRoom.fields.name'), dataIndex: 'name' },
    { title: t('meetingRoom.fields.capacity'), dataIndex: 'capacity' },
    { title: t('meetingRoom.fields.location'), dataIndex: 'location' },
    { title: t('meetingRoom.fields.equipment'), dataIndex: 'equipment' },
    {
      title: t('meetingRoom.fields.requiresApproval'),
      render: (_, r) => (r.requiresApproval ? <Tag color="gold">✓</Tag> : null),
    },
    {
      title: t('meetingRoom.fields.active'),
      render: (_, r) =>
        r.active ? (
          <Tag color="green">{t('meetingRoom.active')}</Tag>
        ) : (
          <Tag>{t('meetingRoom.inactive')}</Tag>
        ),
    },
    { title: '', render: (_, r) => <RowButtons room={r} {...actions} /> },
  ];
}

function RoomFormFields(): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name="name"
        label={t('meetingRoom.fields.name')}
        rules={[{ required: true, whitespace: true, message: t('meetingRoom.validation.name') }]}
      >
        <Input maxLength={120} />
      </Form.Item>
      <Form.Item
        name="capacity"
        label={t('meetingRoom.fields.capacity')}
        rules={[{ required: true }]}
      >
        <InputNumber min={1} max={1000} className="w-full" />
      </Form.Item>
      <Form.Item name="location" label={t('meetingRoom.fields.location')}>
        <Input maxLength={200} />
      </Form.Item>
      <Form.Item name="equipment" label={t('meetingRoom.fields.equipment')}>
        <Input maxLength={500} />
      </Form.Item>
      <Form.Item
        name="requiresApproval"
        label={t('meetingRoom.fields.requiresApproval')}
        valuePropName="checked"
      >
        <Switch />
      </Form.Item>
      <Form.Item name="active" label={t('meetingRoom.fields.active')} valuePropName="checked">
        <Switch />
      </Form.Item>
    </>
  );
}

interface RoomFormModalProps {
  companyId: string | undefined;
  editing: MeetingRoom | null;
  onClose: () => void;
}

function RoomFormModal({ companyId, editing, onClose }: RoomFormModalProps): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const save = useSaveMeetingRoom(companyId);
  const [form] = Form.useForm<MeetingRoomRequest>();
  return (
    <Modal
      open
      title={t(editing ? 'meetingRoom.actions.editRoom' : 'meetingRoom.actions.addRoom')}
      okText={t('meetingRoom.actions.save')}
      cancelText={t('common.cancel')}
      confirmLoading={save.isPending}
      onCancel={onClose}
      onOk={() => {
        form.submit();
      }}
      destroyOnHidden
    >
      {save.error && (
        <Alert className="mb-3" type="error" showIcon title={t(meetingRoomErrorKey(save.error))} />
      )}
      <Form<MeetingRoomRequest>
        form={form}
        layout="vertical"
        initialValues={editing ?? { capacity: 8, requiresApproval: false, active: true, name: '' }}
        onFinish={(values) => {
          const body = { ...values, name: values.name.trim(), version: editing?.version ?? null };
          save.mutate(
            { id: editing?.id, body },
            {
              onSuccess: (room) => {
                notify.success('meetingRoom.done.saveRoom', { name: room.name });
                onClose();
              },
            },
          );
        }}
      >
        <RoomFormFields />
      </Form>
    </Modal>
  );
}

interface CatalogProps {
  companyId: string | undefined;
}

/** Room catalogue for CALENDAR:CREATE holders (US-40 data notes). */
export function MeetingRoomCatalog({ companyId }: CatalogProps): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const rooms = useMeetingRooms(companyId, true);
  const remove = useDeleteMeetingRoom();
  const [editing, setEditing] = useState<MeetingRoom | null | undefined>(undefined);
  const onDelete = (room: MeetingRoom): void => {
    remove.mutate(room.id, {
      onSuccess: () => {
        notify.success('meetingRoom.done.deleteRoom', { name: room.name });
      },
      onError: (e) => {
        notify.error(meetingRoomErrorKey(e));
      },
    });
  };
  return (
    <>
      <div className="mb-3 flex justify-end">
        <Button
          type="primary"
          icon={<PlusOutlined />}
          onClick={() => {
            setEditing(null);
          }}
        >
          {t('meetingRoom.actions.addRoom')}
        </Button>
      </div>
      <Table<MeetingRoom>
        rowKey="id"
        loading={rooms.isLoading}
        dataSource={rooms.data ?? []}
        pagination={false}
        columns={columns(t, { onEdit: setEditing, onDelete })}
      />
      {editing !== undefined && (
        <RoomFormModal
          companyId={companyId}
          editing={editing}
          onClose={() => {
            setEditing(undefined);
          }}
        />
      )}
    </>
  );
}
