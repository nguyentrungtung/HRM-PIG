import '@testing-library/jest-dom/vitest';
import { cleanup, configure } from '@testing-library/react';
import { afterEach } from 'vitest';

configure({ asyncUtilTimeout: 5_000 });

afterEach(() => {
  cleanup();
});

// jsdom has no matchMedia; Ant Design's responsive Form/Grid and the app layout need it. Width queries
// are answered from window.innerWidth (jsdom: 1024 = desktop), so a test can set the viewport (TASK-051).
// Tests run with "reduce motion" on: Ant then skips animations, which never finish in jsdom (TASK-052).
function matchesQuery(query: string): boolean {
  if (query.includes('prefers-reduced-motion: reduce')) {
    return true;
  }
  const min = /min-width:\s*(\d+)px/.exec(query);
  const max = /max-width:\s*(\d+)px/.exec(query);
  if (!min && !max) {
    return false;
  }
  const width = window.innerWidth;
  return (!min || width >= Number(min[1])) && (!max || width <= Number(max[1]));
}

Object.defineProperty(window, 'matchMedia', {
  writable: true,
  value: (query: string): MediaQueryList =>
    ({
      matches: matchesQuery(query),
      media: query,
      onchange: null,
      addEventListener: () => undefined,
      removeEventListener: () => undefined,
      dispatchEvent: () => false,
    }) as unknown as MediaQueryList,
});

// jsdom has no ResizeObserver; Ant Design's Tree / TreeSelect (virtual list) needs it.
class NoopResizeObserver {
  observe(): void {
    // jsdom does no layout: nothing ever resizes
  }
  unobserve(): void {
    // nothing to stop
  }
  disconnect(): void {
    // nothing to stop
  }
}
Object.defineProperty(window, 'ResizeObserver', { writable: true, value: NoopResizeObserver });

// jsdom does no layout: the formatted text editor (ProseMirror, TASK-062) asks for rectangles when it
// scrolls the caret into view.
const noRects = (): DOMRectList => Object.assign([] as DOMRect[], { item: () => null });
Range.prototype.getClientRects = noRects;
Range.prototype.getBoundingClientRect = () => new DOMRect();
Element.prototype.getClientRects = noRects;
document.elementFromPoint = () => null;
