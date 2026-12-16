import {
  Button,
  Card,
  Form,
  Input,
  InputNumber,
  Modal,
  Space,
  Table,
  Tag,
  type TableColumnsType,
} from 'antd';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { richTextMax } from '../../../shared/ui/formRules';
import { RichTextInput } from '../../../shared/ui/RichTextInput';
import { Link, useNavigate } from 'react-router';
import { paths } from '../../../shared/paths';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import { useUpdateWorkflowSettings, useWorkflowSettings } from '../api/useDelegations';
import { useChangeRequestType, useRequestTypes, type RequestType } from '../api/useRequestTypes';
import { ErrorAlert } from '../components/ErrorAlert';

/** Most visible characters of a request type description (TASK-062). */
const DESCRIPTION_MAX = 500;

interface Rights {
  update: boolean;
  remove: boolean;
}

interface RowActions {
  toggle: (type: RequestType) => void;
  remove: (type: RequestType) => void;
  /** The row whose request is open: only its button is busy. */
  busyId: string | null;
}

function RowButtons({
  type,
  rights,
  actions,
}: {
  type: RequestType;
  rights: Rights;
  actions: RowActions;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Space>
      {rights.update && (
        <Button
          size="small"
          loading={actions.busyId === type.id}
          onClick={() => {
            actions.toggle(type);
          }}
        >
          {t(type.status === 'ACTIVE' ? 'workflow.types.deactivate' : 'workflow.types.activate')}
        </Button>
      )}
      {rights.remove && !type.templateCode && (
        <Button
          size="small"
          danger
          onClick={() => {
            actions.remove(type);
          }}
        >
          {t('workflow.delete')}
        </Button>
      )}
    </Space>
  );
}

function columns(t: TFunction, rights: Rights, actions: RowActions): TableColumnsType<RequestType> {
  return [
    {
      title: t('workflow.types.name'),
      dataIndex: 'name',
      render: (name: string, type: RequestType) => (
        <Space>
          <Link to={paths.requestType(type.id)}>{name}</Link>
          {type.templateCode && <Tag>{t('workflow.types.template')}</Tag>}
        </Space>
      ),
    },
    {
      title: t('workflow.types.status'),
      dataIndex: 'status',
      render: (status: RequestType['status']) => (
        <Tag color={status === 'ACTIVE' ? 'green' : undefined}>
          {t(`workflow.statuses.${status}`)}
        </Tag>
      ),
    },
    {
      title: t('workflow.types.fields'),
      key: 'fields',
      render: (_: unknown, type: RequestType) => type.fields.length,
    },
    {
      title: t('workflow.types.steps'),
      key: 'steps',
      render: (_: unknown, type: RequestType) => type.steps.length,
    },
    {
      title: t('workflow.types.actions'),
      key: 'actions',
      render: (_: unknown, type: RequestType) => (
        <RowButtons type={type} rights={rights} actions={actions} />
      ),
    },
  ];
}

/** Activate / deactivate (undoable, no question) and delete (asks first) of one row at a time. */
function useRowActions(): RowActions & { change: ReturnType<typeof useChangeRequestType> } {
  const { t } = useTranslation();
  const confirm = useConfirm();
  const notify = useNotify();
  const change = useChangeRequestType();
  const [busyId, setBusyId] = useState<string | null>(null);
  const toggle = (type: RequestType): void => {
    if (busyId !== null) {
      return;
    }
    const kind = type.status === 'ACTIVE' ? 'deactivate' : 'activate';
    setBusyId(type.id);
    change.mutate(
      { kind, id: type.id },
      {
        onSuccess: () => {
          notify.success(`workflow.types.done.${kind}`, { name: type.name });
        },
        onSettled: () => {
          setBusyId(null);
        },
      },
    );
  };
  const remove = (type: RequestType): void => {
    confirm({
      title: t('workflow.types.deleteConfirm', { name: type.name }),
      description: t('workflow.types.deleteDescription'),
      confirmText: t('workflow.delete'),
      onConfirm: async () => {
        await change.mutateAsync({ kind: 'delete', id: type.id });
        notify.success('workflow.types.done.delete', { name: type.name });
      },
    });
  };
  return { toggle, remove, busyId, change };
}

/** Name and description of a new type; it starts inactive, its fields and route are set on its page (AC2). */
function CreateDialog({
  companyId,
  onClose,
}: {
  companyId: string;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const navigate = useNavigate();
  const change = useChangeRequestType();
  const [form] = Form.useForm<{ name: string; description?: string }>();
  return (
    <Modal
      open
      title={t('workflow.types.add')}
      okText={t('workflow.save')}
      cancelText={t('workflow.cancel')}
      confirmLoading={change.isPending}
      onOk={() => {
        form.submit();
      }}
      onCancel={onClose}
    >
      <ErrorAlert error={change.error} />
      <Form
        form={form}
        layout="vertical"
        onFinish={({ name, description }) => {
          const body = { name, description: description ?? null, fields: [], steps: [] };
          void change.mutateAsync({ kind: 'create', companyId, body }).then(
            (created) => {
              notify.success('workflow.types.done.create', { name });
              if (created) {
                void navigate(paths.requestType(created.id));
              }
            },
            () => undefined,
          );
        }}
      >
        <Form.Item
          label={t('workflow.types.name')}
          name="name"
          rules={[{ required: true, whitespace: true, max: 100, message: t('workflow.required') }]}
        >
          <Input />
        </Form.Item>
        <Form.Item
          label={t('workflow.types.description')}
          name="description"
          tooltip={t('workflow.types.descriptionHint')}
          rules={[richTextMax(DESCRIPTION_MAX, t)]}
        >
          <RichTextInput max={DESCRIPTION_MAX} ariaLabel={t('workflow.types.description')} />
        </Form.Item>
      </Form>
    </Modal>
  );
}

function ReminderSettingsBar({
  companyId,
  canUpdate,
}: {
  companyId: string | undefined;
  canUpdate: boolean;
}): ReactElement | null {
  const { t } = useTranslation();
  const notify = useNotify();
  const settings = useWorkflowSettings(companyId);
  const update = useUpdateWorkflowSettings(companyId);
  const [draft, setDraft] = useState<{ companyId: string; value: number | null } | null>(null);
  const hours =
    draft && draft.companyId === companyId
      ? draft.value
      : (settings.data?.approvalReminderHours ?? 24);

  if (!companyId || (!settings.data && !canUpdate)) {
    return null;
  }
  return (
    <Card size="small" className="mb-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span>{t('workflow.settings.reminderLabel')}</span>
        <Space>
          <InputNumber
            aria-label={t('workflow.settings.reminderLabel')}
            min={1}
            max={168}
            disabled={!canUpdate}
            value={hours}
            onChange={(v) => {
              setDraft({ companyId, value: typeof v === 'number' ? v : null });
            }}
          />
          <span>{t('workflow.settings.hoursUnit')}</span>
          {canUpdate && (
            <Button
              loading={update.isPending}
              disabled={hours === null}
              onClick={() => {
                if (hours === null) return;
                void update.mutateAsync(hours).then(
                  () => {
                    setDraft(null);
                    notify.success(t('workflow.settings.saved'));
                  },
                  () => undefined,
                );
              }}
            >
              {t('workflow.save')}
            </Button>
          )}
        </Space>
      </div>
      <ErrorAlert error={update.error} />
    </Card>
  );
}

/** Request types of the working company (US-11, TASK-026): templates first, create, activate, delete. */
export function RequestTypesPage(): ReactElement {
  const { t } = useTranslation();
  const me = useMe();
  const { companyId } = useWorkingCompany();
  const types = useRequestTypes(companyId);
  const actions = useRowActions();
  const [creating, setCreating] = useState(false);
  const rights: Rights = {
    update: can(me.data, companyId, 'REQUEST_TYPES:UPDATE'),
    remove: can(me.data, companyId, 'REQUEST_TYPES:DELETE'),
  };
  return (
    <section>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-xl font-semibold">{t('workflow.types.title')}</h1>
        {can(me.data, companyId, 'REQUEST_TYPES:CREATE') && (
          <Button
            type="primary"
            disabled={!companyId}
            onClick={() => {
              setCreating(true);
            }}
          >
            {t('workflow.types.add')}
          </Button>
        )}
      </div>
      <ReminderSettingsBar companyId={companyId} canUpdate={rights.update} />
      <ErrorAlert error={types.error ?? actions.change.error} />
      <Table<RequestType>
        rowKey="id"
        loading={types.isLoading}
        dataSource={types.data ?? []}
        pagination={false}
        columns={columns(t, rights, actions)}
      />
      {creating && companyId && (
        <CreateDialog
          companyId={companyId}
          onClose={() => {
            setCreating(false);
          }}
        />
      )}
    </section>
  );
}
