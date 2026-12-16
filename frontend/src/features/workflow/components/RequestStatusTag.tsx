import { Tag } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { RequestStatus } from '../api/useRequests';

const COLOR: Record<RequestStatus, string> = {
  PENDING: 'gold',
  IN_REVIEW: 'processing',
  APPROVED: 'success',
  REJECTED: 'error',
  CANCELLED: 'default',
  REVOKED: 'magenta',
};

/** Coloured status tag for a request. */
export function RequestStatusTag({ status }: { status: RequestStatus }): ReactElement {
  const { t } = useTranslation();
  return <Tag color={COLOR[status]}>{t(`workflow.requests.statuses.${status}`)}</Tag>;
}
