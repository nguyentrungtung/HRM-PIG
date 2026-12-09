import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Outlet } from 'react-router';

/** Page frame: header + content. Permission-based menu comes with TASK-012/TASK-015. */
export function AppLayout(): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="min-h-screen bg-bg font-sans text-text">
      <header className="flex h-14 items-center border-b border-border bg-surface px-4">
        <span className="text-base font-semibold text-primary">{t('app.name')}</span>
      </header>
      <main className="mx-auto w-full max-w-7xl p-4">
        <Outlet />
      </main>
    </div>
  );
}
