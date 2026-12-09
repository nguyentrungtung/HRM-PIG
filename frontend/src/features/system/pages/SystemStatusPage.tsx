import { Button, Result, Skeleton } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useHealth } from '../api/useHealth';

/** Shows whether the backend answers (loading / error + retry / success). */
export function SystemStatusPage(): ReactElement {
  const { t } = useTranslation();
  const health = useHealth();

  if (health.isPending) {
    return <Skeleton active />;
  }
  if (health.isError) {
    return (
      <Result
        status="error"
        title={t('system.status.error')}
        extra={
          <Button
            type="primary"
            onClick={() => {
              void health.refetch();
            }}
          >
            {t('system.status.retry')}
          </Button>
        }
      />
    );
  }
  return <Result status="success" title={t('system.status.ok')} />;
}
