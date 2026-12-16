import { BellOutlined } from '@ant-design/icons';
import { Badge, Button, List, Popover, Typography } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { paths } from '../../../shared/paths';
import { useWorkingCompany } from '../../workspace';
import {
  useMarkAllNotificationsRead,
  useMarkNotificationRead,
  useNotifications,
  useUnreadCount,
  type NotificationItem,
} from '../api/useNotificationApi';

function BellRow({
  item,
  onPick,
}: {
  item: NotificationItem;
  onPick: (n: NotificationItem) => void;
}): ReactElement {
  return (
    <List.Item
      className="cursor-pointer hover:opacity-80"
      onClick={() => {
        onPick(item);
      }}
    >
      <List.Item.Meta
        title={<span className={item.readAt ? 'opacity-70' : 'font-semibold'}>{item.title}</span>}
        description={<span className="line-clamp-2 text-xs">{item.body}</span>}
      />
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

/** Header notification bell with live unread badge + quick popover (US-17). */
export function NotificationBell(): ReactElement | null {
  const { t } = useTranslation();
  const { companyId } = useWorkingCompany();
  const [open, setOpen] = useState(false);
  const unread = useUnreadCount(companyId);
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
          <Button
            type="text"
            icon={<BellOutlined />}
            aria-label={t('notification.bell.ariaLabel')}
            onClick={() => {
              setOpen((prev) => !prev);
            }}
          />
        </Badge>
      </span>
    </Popover>
  );
}
