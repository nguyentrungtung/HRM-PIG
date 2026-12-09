import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';

/** Temporary home screen until the dashboard exists. */
export function HomePage(): ReactElement {
  const { t } = useTranslation();
  return <h1 className="text-2xl font-semibold">{t('home.title')}</h1>;
}
