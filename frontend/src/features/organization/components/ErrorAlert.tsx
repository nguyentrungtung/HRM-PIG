import { Alert } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { ApiError } from '../../../shared/api/client';
import { errorMessage } from '../api/errors';

/** Shows a failed organization call in the user's language. */
export function ErrorAlert({ error }: { error: ApiError | null }): ReactElement | null {
  const { t } = useTranslation();
  if (!error) {
    return null;
  }
  const { key, values } = errorMessage(error);
  return <Alert className="mb-4" type="error" showIcon title={t(key, values)} />;
}
