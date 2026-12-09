import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterEach } from 'vitest';

afterEach(() => {
  cleanup();
});

// jsdom has no matchMedia; Ant Design's responsive Form/Grid needs it.
Object.defineProperty(window, 'matchMedia', {
  writable: true,
  value: (query: string): MediaQueryList =>
    ({
      matches: false,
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
