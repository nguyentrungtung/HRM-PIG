import type { ReactElement, ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Outlet } from 'react-router';

interface AppLayoutProps {
  /** Right side of the header (account menu); the app layer passes it so shared/ stays feature-free. */
  headerExtra?: ReactNode;
  /** Main navigation, built by the app layer from the features the user may use. */
  nav?: ReactNode;
}

/** Page frame: header + content. Permission-based menu comes with TASK-015. */
export function AppLayout({ headerExtra, nav }: AppLayoutProps): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="min-h-screen bg-bg font-sans text-text">
      <header className="flex min-h-14 flex-wrap items-center justify-between gap-x-4 gap-y-2 border-b border-border bg-surface px-4 py-2">
        <div className="flex flex-wrap items-center gap-x-6 gap-y-2">
          <span className="text-base font-semibold text-primary">{t('app.name')}</span>
          {nav}
        </div>
        {headerExtra}
      </header>
      <main className="mx-auto w-full max-w-7xl p-4">
        <Outlet />
      </main>
    </div>
  );
}
