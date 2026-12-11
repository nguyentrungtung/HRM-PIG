import { useIsFetching } from '@tanstack/react-query';
import { useEffect, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useLocation, useNavigation } from 'react-router';

/** The bar stays at least this long, so even an instant page change is seen (TASK-053 AC3). */
const MIN_MS = 300;

/** True once {@link MIN_MS} has passed since `visit` started (visit 0 = none yet). */
function useMinimumPassed(visit: number): boolean {
  const [passed, setPassed] = useState(0);
  useEffect(() => {
    if (visit === 0) {
      return undefined;
    }
    const timer = setTimeout(() => {
      setPassed(visit);
    }, MIN_MS);
    return () => {
      clearTimeout(timer);
    };
  }, [visit]);
  return passed === visit;
}

/** The path the router is loading (lazy page code or loaders), or null when it is not leaving this page. */
function useLeavingTo(pathname: string): string | null {
  const navigation = useNavigation();
  return navigation.state !== 'idle' && navigation.location.pathname !== pathname
    ? navigation.location.pathname
    : null;
}

/**
 * Some query a mounted page waits on has no data yet = a page's first load. Refetches of data already shown do not
 * count, nor do requests a page left behind (no observer any more) — they must not hold the bar on the next page.
 */
function useFirstDataLoading(): boolean {
  return (
    useIsFetching({
      predicate: (query) => query.state.data === undefined && query.getObserversCount() > 0,
    }) > 0
  );
}

/**
 * True from a page change until the new page is in: the router has loaded it, its first data has arrived (or failed) and
 * {@link MIN_MS} has passed. A page change = a new target path: the router leaving for it, or the path changing to it.
 * Leaving for a path and then arriving there is one change; a new target while one still loads restarts the minimum.
 */
function usePageChange(): boolean {
  const { pathname } = useLocation();
  const leavingTo = useLeavingTo(pathname);
  const firstData = useFirstDataLoading();
  const target = leavingTo ?? pathname;

  const [path, setPath] = useState(target);
  const [visit, setVisit] = useState(0);
  const [finished, setFinished] = useState(0);
  const minimumPassed = useMinimumPassed(visit);
  if (target !== path) {
    setPath(target);
    setVisit(visit + 1);
    return true;
  }

  const active = visit !== finished;
  const loading = !minimumPassed || leavingTo !== null || firstData;
  if (active && !loading) {
    setFinished(visit);
  }
  return active && loading;
}

/**
 * Thin bar along the top edge on every page change (TASK-053 AC1–AC2). Background refetches, query-string changes and
 * the first page show nothing (AC4). It stands still when the OS asks for reduced motion (AC5).
 */
export function NavigationProgress(): ReactElement | null {
  const { t } = useTranslation();
  if (!usePageChange()) {
    return null;
  }
  return (
    <div
      role="progressbar"
      aria-label={t('layout.loadingPage')}
      className="fixed inset-x-0 top-0 z-[1100] h-0.5 overflow-hidden bg-primary/20"
    >
      <div className="h-full w-1/3 animate-nav-progress bg-primary motion-reduce:w-full motion-reduce:animate-none" />
    </div>
  );
}
