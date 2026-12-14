import { Tag } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { AdvanceStatus } from '../api/useAdvances';

const STATUS_COLOR: Record<AdvanceStatus, string> = {
  PENDING_APPROVAL: 'gold',
  REJECTED: 'red',
  CANCELLED: 'default',
  PENDING_DISBURSEMENT: 'blue',
  DISBURSED: 'cyan',
  PENDING_CONFIRMATION: 'purple',
  SETTLED: 'green',
};

export function AdvanceStatusTag({
  status,
  overdue = false,
}: {
  status: AdvanceStatus;
  overdue?: boolean;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <span className="inline-flex flex-wrap items-center gap-1">
      <Tag color={STATUS_COLOR[status]}>{t(`advance.statuses.${status}`)}</Tag>
      {overdue ? <Tag color="error">{t('advance.list.overdueTag')}</Tag> : null}
    </span>
  );
}
