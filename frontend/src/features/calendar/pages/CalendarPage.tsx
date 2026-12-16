import { Typography } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';

export function CalendarPage(): ReactElement {
  const { t } = useTranslation();
  return (
    <section>
      <Typography.Title level={3}>{t('calendar.nav.title')}</Typography.Title>
    </section>
  );
}
