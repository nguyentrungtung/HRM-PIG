import { Alert, Button } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';

/** A list that could not be loaded: says so (not "empty") and offers a retry (TASK-049 AC6). */
export function QueryError({ onRetry }: { onRetry: () => void }): ReactElement {
  const { t } = useTranslation();
  return (
    <Alert
      className="mb-4"
      type="error"
      showIcon
      title={t('organization.errors.loadFailed')}
      action={
        <Button size="small" onClick={onRetry}>
          {t('organization.retry')}
        </Button>
      }
    />
  );
}
