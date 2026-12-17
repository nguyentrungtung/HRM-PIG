import { Alert } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { correspondenceErrorKey } from '../api/errors';

export function ErrorAlert({ error }: { error: Error | null }): ReactElement | null {
  const { t } = useTranslation();
  if (!error) return null;
  return <Alert type="error" showIcon title={t(correspondenceErrorKey(error))} className="mb-4" />;
}
