import { ArrowLeftOutlined, DownloadOutlined } from '@ant-design/icons';
import { Alert, Card, Space, Tag, Typography } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams } from 'react-router';
import { paths } from '../../../shared/paths';
import { RichTextDisplay } from '../../../shared/ui/RichTextDisplay';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import {
  notificationErrorKey,
  useAnnouncement,
  type AnnouncementAttachment,
} from '../api/useNotificationApi';

function AttachmentsList({
  id,
  items,
}: {
  id: string;
  items: AnnouncementAttachment[];
}): ReactElement | null {
  const { t } = useTranslation();
  if (items.length === 0) return null;
  return (
    <div className="border-t border-border pt-3">
      <Typography.Text strong>{t('notification.announcements.attachments')}</Typography.Text>
      <div className="mt-2 flex flex-wrap gap-2">
        {items.map((a) => (
          <a
            key={a.attachmentId}
            href={`/api/v1/announcements/${encodeURIComponent(id)}/attachments/${encodeURIComponent(a.attachmentId)}`}
            className="inline-flex items-center gap-1 rounded border border-border px-2 py-1 text-sm"
          >
            <DownloadOutlined /> {a.originalName}
          </a>
        ))}
      </div>
    </div>
  );
}

export function AnnouncementDetailPage(): ReactElement {
  const { t } = useTranslation();
  const { id } = useParams<{ id: string }>();
  const me = useMe();
  const { companyId } = useWorkingCompany();
  const detail = useAnnouncement(id);
  const canCreate = can(me.data, companyId, 'ANNOUNCEMENTS:CREATE');

  if (detail.error)
    return <Alert type="error" showIcon title={t(notificationErrorKey(detail.error))} />;
  const d = detail.data;
  return (
    <section className="space-y-4">
      <Link to={paths.announcements} className="inline-flex items-center gap-1 text-sm">
        <ArrowLeftOutlined /> {t('notification.announcements.back')}
      </Link>
      <Card loading={detail.isLoading}>
        {d && (
          <div className="space-y-3">
            <Typography.Title level={3} className="!mb-1">
              {d.title}
            </Typography.Title>
            <Space wrap className="text-sm opacity-75">
              <span>{d.authorName}</span>
              <span>{d.publishedAt.slice(0, 16).replace('T', ' ')}</span>
              <Tag>
                {d.targetType === 'UNIT'
                  ? (d.targetUnitName ?? t('notification.announcements.unitSubtree'))
                  : t('notification.announcements.companyWide')}
              </Tag>
              {canCreate && (
                <Tag color="blue">
                  {t('notification.announcements.readStats')}: {d.readCount}/{d.recipientCount}
                </Tag>
              )}
            </Space>
            <RichTextDisplay html={d.content} />
            <AttachmentsList id={d.id} items={d.attachments} />
          </div>
        )}
      </Card>
    </section>
  );
}
