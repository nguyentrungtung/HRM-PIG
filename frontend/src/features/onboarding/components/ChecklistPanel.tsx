import { Alert, Button, Form, Input, Modal, Progress, Select, Space, Table, Tag } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { errorKey, incompleteTitles } from '../api/errors';
import {
  useChecklistAction,
  type ChecklistAction,
  type ChecklistDetail,
  type ChecklistItem,
  type ReturnCondition,
} from '../api/useOnboarding';

const STATUS_COLOR: Record<string, string> = {
  OPEN: 'blue',
  CLOSED: 'green',
  CANCELLED: 'default',
  PENDING: 'gold',
  DONE: 'green',
  SKIPPED: 'default',
};

function ReturnAssetModal({
  item,
  pending,
  onSave,
  onClose,
}: {
  item: ChecklistItem;
  pending: boolean;
  onSave: (returnCondition: ReturnCondition, note?: string) => Promise<void>;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<{ returnCondition: ReturnCondition; note?: string }>();
  const submit = async () => {
    const v = await form.validateFields();
    await onSave(v.returnCondition, v.note?.trim() ?? undefined);
  };
  return (
    <Modal
      open
      destroyOnHidden
      title={t('onboarding.checklists.returnTitle', { code: item.assetCode ?? '' })}
      okText={t('common.save')}
      confirmLoading={pending}
      onCancel={onClose}
      onOk={() => {
        void submit();
      }}
    >
      <Form form={form} layout="vertical" initialValues={{ returnCondition: 'GOOD' }}>
        <Form.Item
          name="returnCondition"
          label={t('onboarding.checklists.returnCondition')}
          rules={[{ required: true, message: t('onboarding.checklists.returnConditionRequired') }]}
        >
          <Select
            options={(['GOOD', 'BROKEN', 'LOST'] as const).map((c) => ({
              value: c,
              label: t(`onboarding.returnConditions.${c}`),
            }))}
          />
        </Form.Item>
        <Form.Item name="note" label={t('onboarding.checklists.note')}>
          <Input />
        </Form.Item>
      </Form>
    </Modal>
  );
}

function SkipModal({
  pending,
  onSave,
  onClose,
}: {
  pending: boolean;
  onSave: (reason: string) => Promise<void>;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<{ reason: string }>();
  const submit = async () => {
    const v = await form.validateFields();
    await onSave(v.reason.trim());
  };
  return (
    <Modal
      open
      destroyOnHidden
      title={t('onboarding.checklists.skipTitle')}
      okText={t('common.save')}
      confirmLoading={pending}
      onCancel={onClose}
      onOk={() => {
        void submit();
      }}
    >
      <Form form={form} layout="vertical">
        <Form.Item
          name="reason"
          label={t('onboarding.checklists.skipReason')}
          rules={[
            {
              required: true,
              whitespace: true,
              message: t('onboarding.checklists.skipReasonRequired'),
            },
          ]}
        >
          <Input />
        </Form.Item>
      </Form>
    </Modal>
  );
}

function ItemActions({
  item,
  open,
  pending,
  onComplete,
  onSkip,
}: {
  item: ChecklistItem;
  open: boolean;
  pending: boolean;
  onComplete: () => void;
  onSkip: () => void;
}): ReactElement | null {
  const { t } = useTranslation();
  if (!open || item.status !== 'PENDING') return null;
  return (
    <Space size="small">
      {item.canComplete && (
        <Button size="small" type="link" loading={pending} onClick={onComplete}>
          {t('onboarding.checklists.complete')}
        </Button>
      )}
      {item.canSkip && (
        <Button size="small" type="link" onClick={onSkip}>
          {t('onboarding.checklists.skip')}
        </Button>
      )}
    </Space>
  );
}

function ItemsTable({
  items,
  open,
  pending,
  onComplete,
  onSkip,
}: {
  items: ChecklistItem[];
  open: boolean;
  pending: boolean;
  onComplete: (item: ChecklistItem) => void;
  onSkip: (item: ChecklistItem) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Table<ChecklistItem>
      rowKey="id"
      size="small"
      pagination={false}
      dataSource={items}
      columns={[
        {
          title: t('onboarding.checklists.item'),
          render: (_, r) => (
            <div>
              <span className="font-medium">{r.title}</span>
              {r.skipReason && <div className="text-xs text-neutral-500">{r.skipReason}</div>}
            </div>
          ),
        },
        { title: t('onboarding.checklists.assignee'), dataIndex: 'assigneeName' },
        { title: t('onboarding.checklists.dueDate'), dataIndex: 'dueDate' },
        {
          title: t('onboarding.checklists.status'),
          render: (_, r) => (
            <Tag color={STATUS_COLOR[r.status]}>{t(`onboarding.itemStatuses.${r.status}`)}</Tag>
          ),
        },
        {
          key: 'actions',
          render: (_, r) => (
            <ItemActions
              item={r}
              open={open}
              pending={pending}
              onComplete={() => {
                onComplete(r);
              }}
              onSkip={() => {
                onSkip(r);
              }}
            />
          ),
        },
      ]}
    />
  );
}

function ChecklistHeader({
  checklist,
  pending,
  onSync,
  onClose,
}: {
  checklist: ChecklistDetail;
  pending: boolean;
  onSync: () => void;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const open = checklist.status === 'OPEN';
  const closeKey =
    checklist.kind === 'OFFBOARDING'
      ? 'onboarding.checklists.close'
      : 'onboarding.checklists.closeOnboarding';
  return (
    <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
      <Space wrap>
        <span className="font-semibold">
          {t(`onboarding.kinds.${checklist.kind}`)} · {checklist.employeeName} (
          {checklist.employeeCode})
        </span>
        <Tag color={STATUS_COLOR[checklist.status]}>
          {t(`onboarding.statuses.${checklist.status}`)}
        </Tag>
        <span className="text-xs text-neutral-500">{checklist.referenceDate}</span>
      </Space>
      {open && (
        <Space wrap>
          {checklist.canManage && checklist.kind === 'OFFBOARDING' && (
            <Button size="small" loading={pending} onClick={onSync}>
              {t('onboarding.checklists.syncAssets')}
            </Button>
          )}
          {checklist.canClose && (
            <Button size="small" type="primary" loading={pending} onClick={onClose}>
              {t(closeKey)}
            </Button>
          )}
        </Space>
      )}
    </div>
  );
}

function ErrorBanner({ error }: { error: Error | null }): ReactElement | null {
  const { t } = useTranslation();
  if (!error) return null;
  const titles = incompleteTitles(error);
  const text = titles.length
    ? t('onboarding.checklists.incompleteBanner', { titles: titles.join(', ') })
    : t(errorKey(error));
  return <Alert className="mb-3" type="error" showIcon title={text} />;
}

function ChecklistModals({
  modal,
  pending,
  onClose,
  onRun,
}: {
  modal: { type: 'return' | 'skip'; item: ChecklistItem } | null;
  pending: boolean;
  onClose: () => void;
  onRun: (payload: ChecklistAction, msgKey: string) => Promise<void>;
}): ReactElement | null {
  if (!modal) return null;
  if (modal.type === 'return') {
    return (
      <ReturnAssetModal
        item={modal.item}
        pending={pending}
        onClose={onClose}
        onSave={(returnCondition, note) =>
          onRun(
            { kind: 'complete', itemId: modal.item.id, body: { returnCondition, note } },
            'onboarding.checklists.completed',
          )
        }
      />
    );
  }
  return (
    <SkipModal
      pending={pending}
      onClose={onClose}
      onSave={(reason) =>
        onRun({ kind: 'skip', itemId: modal.item.id, reason }, 'onboarding.checklists.skipped')
      }
    />
  );
}

export function ChecklistPanel({ checklist }: { checklist: ChecklistDetail }): ReactElement {
  const notify = useNotify();
  const act = useChecklistAction(checklist.id);
  const [modal, setModal] = useState<{ type: 'return' | 'skip'; item: ChecklistItem } | null>(null);
  const pct = checklist.totalItems
    ? Math.round((checklist.resolvedItems * 100) / checklist.totalItems)
    : 100;
  const run = async (payload: ChecklistAction, msgKey: string) => {
    try {
      await act.mutateAsync(payload);
      notify.success(msgKey);
      setModal(null);
    } catch {
      /* ErrorBanner renders act.error */
    }
  };
  return (
    <div className="mb-6 rounded border border-neutral-200 p-4 dark:border-neutral-800">
      <ChecklistHeader
        checklist={checklist}
        pending={act.isPending}
        onSync={() => {
          void run({ kind: 'syncAssets' }, 'onboarding.checklists.synced');
        }}
        onClose={() => {
          void run({ kind: 'close' }, 'onboarding.checklists.closed');
        }}
      />
      <Progress percent={pct} size="small" className="mb-3" />
      <ErrorBanner error={act.error} />
      <ItemsTable
        items={checklist.items}
        open={checklist.status === 'OPEN'}
        pending={act.isPending}
        onComplete={(item) => {
          if (item.assetId) setModal({ type: 'return', item });
          else void run({ kind: 'complete', itemId: item.id }, 'onboarding.checklists.completed');
        }}
        onSkip={(item) => {
          setModal({ type: 'skip', item });
        }}
      />
      <ChecklistModals
        modal={modal}
        pending={act.isPending}
        onClose={() => {
          setModal(null);
        }}
        onRun={run}
      />
    </div>
  );
}
