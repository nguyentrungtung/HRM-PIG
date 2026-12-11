import { useEffect, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigation } from 'react-router';

/** A navigation that finishes sooner than this shows nothing, so fast page changes do not flicker. */
const DELAY_MS = 200;

/**
 * Thin bar along the top edge while the router loads the next page (lazy chunk or loader) for longer than
 * {@link DELAY_MS} (TASK-052 AC6). It stands still when the OS asks for reduced motion (AC7).
 */
export function NavigationProgress(): ReactElement | null {
  const { t } = useTranslation();
  const navigation = useNavigation();
  const target = navigation.state === 'idle' ? undefined : navigation.location.key;
  // the navigation whose delay has passed; a newer navigation starts its own delay
  const [slow, setSlow] = useState<string>();

  useEffect(() => {
    if (target === undefined) {
      return undefined;
    }
    const timer = setTimeout(() => {
      setSlow(target);
    }, DELAY_MS);
    return () => {
      clearTimeout(timer);
    };
  }, [target]);

  if (target === undefined || slow !== target) {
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
