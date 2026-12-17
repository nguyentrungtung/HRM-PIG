import { Tag } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { LetterStatus } from '../api/useCorrespondence';

/** High-contrast hex tag colors meeting WCAG AA ≥ 4.5:1 with white text across light/dark themes. */
const STATUS_HEX: Record<LetterStatus, string> = {
  NEW: '#0969DA',
  IN_PROGRESS: '#9A6700',
  COMPLETED: '#1A7F37',
  DRAFT: '#59636E',
  PENDING_APPROVAL: '#8250DF',
  NUMBERED: '#1F6FEB',
  PUBLISHED: '#116329',
  CANCELLED: '#424A53',
};

export function LetterStatusTag({
  status,
  overdue = false,
}: {
  status: LetterStatus;
  overdue?: boolean;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <span className="inline-flex flex-wrap items-center gap-1">
      <Tag color={STATUS_HEX[status]}>{t(`correspondence.statuses.${status}`)}</Tag>
      {overdue ? <Tag color="#D1242F">{t('correspondence.incoming.overdueTag')}</Tag> : null}
    </span>
  );
}
