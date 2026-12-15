import { Alert } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { errorKey, errorValues } from '../api/errors';

/** Shows a failed attendance call in the user's language. */
export function ErrorAlert({ error }: { error: Error | null }): ReactElement | null {
  const { t } = useTranslation();
  if (!error) {
    return null;
  }
  return (
    <Alert className="mb-4" type="error" showIcon title={t(errorKey(error), errorValues(error))} />
  );
}
