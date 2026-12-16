import { Alert } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { payrollErrorKey, payrollErrorValues } from '../api/errors';

interface Props {
  error: Error | null;
}

/** Displays a payroll RFC 9457 error message in the user's language. */
export function PayrollErrorAlert({ error }: Props): ReactElement | null {
  const { t } = useTranslation();
  if (!error) {
    return null;
  }
  return (
    <Alert
      className="mb-4"
      type="error"
      showIcon
      title={t(payrollErrorKey(error), payrollErrorValues(error))}
    />
  );
}
