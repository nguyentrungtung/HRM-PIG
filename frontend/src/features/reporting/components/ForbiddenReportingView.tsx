import { Alert, Typography } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';

export function ForbiddenReportingView({ titleKey }: { titleKey: string }): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="p-4 sm:p-6">
      <Typography.Title level={3} className="!mt-0">
        {t(titleKey)}
      </Typography.Title>
      <Alert type="error" showIcon title={t('reporting.errors.forbidden')} />
    </div>
  );
}
