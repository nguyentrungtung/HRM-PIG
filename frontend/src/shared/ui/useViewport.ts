import { useSyncExternalStore } from 'react';

/** Layout breakpoints of docs/architecture/ui-design-system.md §3 (same as Tailwind `sm` and `lg`). */
const MOBILE = '(max-width: 639px)';
const TABLET = '(max-width: 1023px)';

export type Viewport = 'mobile' | 'tablet' | 'desktop';

function subscribe(onChange: () => void): () => void {
  const lists = [MOBILE, TABLET].map((query) => window.matchMedia(query));
  for (const list of lists) {
    list.addEventListener('change', onChange);
  }
  return () => {
    for (const list of lists) {
      list.removeEventListener('change', onChange);
    }
  };
}

function current(): Viewport {
  if (window.matchMedia(MOBILE).matches) {
    return 'mobile';
  }
  return window.matchMedia(TABLET).matches ? 'tablet' : 'desktop';
}

/** Mobile < 640 px (menu in a drawer) · tablet < 1024 px (menu collapsed) · desktop (menu open). */
export function useViewport(): Viewport {
  return useSyncExternalStore(subscribe, current, () => 'desktop');
}
