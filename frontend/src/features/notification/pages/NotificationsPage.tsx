import { Alert, Button, Segmented, Table, Tag, Typography } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { useWorkingCompany } from '../../workspace';
import {
  notificationErrorKey,
  useMarkAllNotificationsRead,
  useMarkNotificationRead,
  useNotifications,
  type NotificationItem,
} from '../api/useNotificationApi';

function buildColumns(
  t: TFunction,
  onOpen: (row: NotificationItem) => void,
): ColumnsType<NotificationItem> {
  return [
    {
      title: t('notification.table.title'),
      render: (_, r) => (
        <Button
          type="link"
          className="!p-0 !font-medium"
          onClick={() => {
            onOpen(r);
          }}
        >
          {r.title}
        </Button>
      ),
    },
    { title: t('notification.table.body'), dataIndex: 'body' },
    {
      title: t('notification.table.time'),
      dataIndex: 'createdAt',
      render: (v: string) => v.slice(0, 16).replace('T', ' '),
    },
    {
      title: t('notification.table.status'),
      render: (_, r) => (
        <Tag color={r.readAt ? undefined : 'blue'}>
          {t(r.readAt ? 'notification.read' : 'notification.unread')}
        </Tag>
      ),
    },
  ];
}

interface HeaderProps {
  unreadOnly: boolean;
  markPending: boolean;
  onFilter: (unread: boolean) => void;
  onMarkAll: () => void;
}

function NotificationsHeader({
  unreadOnly,
  markPending,
  onFilter,
  onMarkAll,
}: HeaderProps): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
      <Typography.Title level={3} className="!mb-0">
        {t('notification.nav.all')}
      </Typography.Title>
      <div className="flex flex-wrap items-center gap-2">
        <Segmented
          value={unreadOnly ? 'unread' : 'all'}
          options={[
            { label: t('notification.filterAll'), value: 'all' },
            { label: t('notification.filterUnread'), value: 'unread' },
          ]}
          onChange={(v) => {
            onFilter(v === 'unread');
          }}
        />
        <Button loading={markPending} onClick={onMarkAll}>
          {t('notification.actions.markAllRead')}
        </Button>
      </div>
    </div>
  );
}

export function NotificationsPage(): ReactElement {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { companyId } = useWorkingCompany();
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [page, setPage] = useState(0);
  const list = useNotifications(companyId, unreadOnly, page, 20);
  const markRead = useMarkNotificationRead(companyId);
  const markAll = useMarkAllNotificationsRead(companyId);
  const err = list.error ?? markRead.error ?? markAll.error;
  const columns = buildColumns(t, (r) => {
    if (!r.readAt) markRead.mutate(r.id);
    void navigate(r.link);
  });

  return (
    <section>
      <NotificationsHeader
        unreadOnly={unreadOnly}
        markPending={markAll.isPending}
        onFilter={(u) => {
          setPage(0);
          setUnreadOnly(u);
        }}
        onMarkAll={() => {
          markAll.mutate();
        }}
      />
      {err && <Alert type="error" showIcon className="mb-3" title={t(notificationErrorKey(err))} />}
      <Table<NotificationItem>
        rowKey="id"
        loading={list.isLoading}
        columns={columns}
        dataSource={list.data?.content ?? []}
        locale={{ emptyText: t('notification.empty') }}
        pagination={{
          current: page + 1,
          pageSize: 20,
          total: list.data?.totalElements ?? 0,
          onChange: (p) => {
            setPage(p - 1);
          },
        }}
      />
    </section>
  );
}
