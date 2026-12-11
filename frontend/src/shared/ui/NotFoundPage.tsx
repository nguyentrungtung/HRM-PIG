import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { paths } from '../paths';

/** 404 screen for unknown routes. */
export function NotFoundPage(): ReactElement {
  const { t } = useTranslation();
  return (
    <section className="flex flex-col items-center gap-4 py-16 text-center">
      <p className="text-5xl font-bold text-text-muted">404</p>
      <h1 className="text-2xl font-semibold">{t('common.notFound.title')}</h1>
      <p className="text-text-muted">{t('common.notFound.description')}</p>
      <Link
        to={paths.home}
        className="rounded-md bg-primary px-4 py-2 text-white focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
      >
        {t('common.notFound.backHome')}
      </Link>
    </section>
  );
}
