import { Alert } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { errorKey } from '../api/errors';

export function ErrorAlert({ error }: { error: Error | null }): ReactElement | null {
  const { t } = useTranslation();
  if (!error) {
    return null;
  }
  return <Alert type="error" showIcon className="mb-3" title={t(errorKey(error))} />;
}
