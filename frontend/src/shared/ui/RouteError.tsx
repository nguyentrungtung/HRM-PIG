import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';

/** Shown when a route fails to render; never exposes the error itself. */
export function RouteError(): ReactElement {
  const { t } = useTranslation();
  return (
    <section role="alert" className="flex flex-col items-center gap-2 py-16 text-center">
      <h1 className="text-2xl font-semibold text-danger">{t('common.error.title')}</h1>
      <p className="text-text-muted">{t('common.error.description')}</p>
    </section>
  );
}
