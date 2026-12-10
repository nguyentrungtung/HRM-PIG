import { useEffect, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useRouteError } from 'react-router';
import { reloadPage } from './reloadPage';

// Browsers word it differently: Chrome "Failed to fetch dynamically imported module",
// Firefox "error loading dynamically imported module", Safari "Importing a module script failed".
const STALE_CHUNK = /dynamically imported module|Importing a module script failed/i;
const RELOADED_AT = 'route-error:reloaded-at';
const RELOAD_GUARD_MS = 10_000;

/**
 * After a new build, a tab still on the old one asks for page chunks that no longer exist: reload
 * once to get the new build; a second failure within a few seconds shows the message instead.
 */
function reloadOnStaleChunk(error: unknown): void {
  if (!(error instanceof Error) || !STALE_CHUNK.test(error.message)) {
    return;
  }
  const last = Number(sessionStorage.getItem(RELOADED_AT));
  if (Date.now() - last < RELOAD_GUARD_MS) {
    return;
  }
  sessionStorage.setItem(RELOADED_AT, String(Date.now()));
  reloadPage();
}

/** Shown when a route fails to render; never exposes the error itself. */
export function RouteError(): ReactElement {
  const { t } = useTranslation();
  const error = useRouteError();

  useEffect(() => {
    reloadOnStaleChunk(error);
  }, [error]);

  return (
    <section role="alert" className="flex flex-col items-center gap-2 py-16 text-center">
      <h1 className="text-2xl font-semibold text-danger">{t('common.error.title')}</h1>
      <p className="text-text-muted">{t('common.error.description')}</p>
    </section>
  );
}
