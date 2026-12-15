import { Tag } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';

/**
 * Red "over quota (4/3)" tag when the request was sent past its type's monthly quota (TASK-036 AC16).
 * Approvers still decide: the tag only tells them.
 */
export function QuotaTag({
  seq,
  limit,
}: {
  seq?: number | null;
  limit?: number | null;
}): ReactElement | null {
  const { t } = useTranslation();
  if (seq === null || seq === undefined || limit === null || limit === undefined || seq <= limit) {
    return null;
  }
  return <Tag color="red">{t('workflow.requests.overQuota', { seq, limit })}</Tag>;
}
