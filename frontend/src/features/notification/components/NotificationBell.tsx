import { BellOutlined } from '@ant-design/icons';
import { Alert, Badge, Button, List, Popover, Typography } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { paths } from '../../../shared/paths';
import { IconButton } from '../../../shared/ui/IconButton';
import { useWorkingCompany } from '../../workspace';
import {
  notificationErrorKey,
  useMarkAllNotificationsRead,
  useMarkNotificationRead,
  useNotifications,
  useUnreadCount,
  type NotificationItem,
} from '../api/useNotificationApi';
import { useNotificationStream } from '../api/useNotificationStream';

function BellRow({
  item,
  onPick,
}: {
  item: NotificationItem;
  onPick: (n: NotificationItem) => void;
}): ReactElement {
  return (
    <List.Item>
      <button
        type="button"
        className="w-full cursor-pointer text-left hover:opacity-80"
        onClick={() => {
          onPick(item);
        }}
      >
        <div className={item.readAt ? 'text-sm opacity-70' : 'text-sm font-semibold'}>
          {item.title}
        </div>
        <div className="line-clamp-2 text-xs opacity-75">{item.body}</div>
      </button>
    </List.Item>
  );
}

function BellContent({
  companyId,
  onClose,
}: {
  companyId: string | undefined;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const list = useNotifications(companyId, false, 0, 5);
  const markRead = useMarkNotificationRead(companyId);
  const markAll = useMarkAllNotificationsRead(companyId);
  const err = list.error ?? markAll.error;

  const openItem = (item: NotificationItem): void => {
    if (!item.readAt) markRead.mutate(item.id);
    onClose();
    void navigate(item.link);
  };

  return (
    <div className="w-80">
      <div className="mb-2 flex items-center justify-between">
        <Typography.Text strong>{t('notification.bell.title')}</Typography.Text>
        <Button
          size="small"
          type="link"
          loading={markAll.isPending}
          onClick={() => {
            markAll.mutate();
          }}
        >
          {t('notification.actions.markAllRead')}
        </Button>
      </div>
      {err && <Alert type="error" showIcon className="mb-2" title={t(notificationErrorKey(err))} />}
      <List
        size="small"
        loading={list.isLoading}
        locale={{ emptyText: t('notification.empty') }}
        dataSource={list.data?.content ?? []}
        renderItem={(item) => <BellRow item={item} onPick={openItem} />}
      />
      <div className="mt-2 border-t border-border pt-2 text-center">
        <Button
          type="link"
          size="small"
          onClick={() => {
            onClose();
            void navigate(paths.notifications);
          }}
        >
          {t('notification.bell.viewAll')}
        </Button>
      </div>
    </div>
  );
}

/** Header notification bell with live SSE unread badge + quick popover (US-17, ADR-0024). */
export function NotificationBell(): ReactElement | null {
  const { t } = useTranslation();
  const { companyId } = useWorkingCompany();
  const [open, setOpen] = useState(false);
  const streamConnected = useNotificationStream(companyId);
  const unread = useUnreadCount(companyId, { polling: !streamConnected });
  if (!companyId) return null;

  return (
    <Popover
      open={open}
      onOpenChange={setOpen}
      trigger="click"
      placement="bottomRight"
      content={
        open ? (
          <BellContent
            companyId={companyId}
            onClose={() => {
              setOpen(false);
            }}
          />
        ) : null
      }
    >
      <span className="inline-flex">
        <Badge count={unread.data?.count ?? 0} size="small" overflowCount={99}>
          <IconButton
            label={t('notification.bell.ariaLabel')}
            icon={<BellOutlined />}
            expanded={open}
            onClick={() => {
              setOpen((prev) => !prev);
            }}
          />
        </Badge>
      </span>
    </Popover>
  );
}
