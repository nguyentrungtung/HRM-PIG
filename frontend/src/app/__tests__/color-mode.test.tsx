import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { theme } from 'antd';
import type { ReactElement } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ColorModeButton } from '../ColorModeButton';
import { AppProviders } from '../providers';

const KEY = 'layout:color-mode';

/** Shows the background colour Ant Design is using, so the test sees the theme actually applied. */
function Surface(): ReactElement {
  const { token } = theme.useToken();
  return <p data-testid="surface">{token.colorBgContainer}</p>;
}

function renderApp(): ReturnType<typeof render> {
  return render(
    <AppProviders>
      <ColorModeButton />
      <Surface />
    </AppProviders>,
  );
}

/** The OS answers "dark" to `prefers-color-scheme: dark` when `dark` is true; reduced motion stays on as in setup. */
function osPrefers(dark: boolean): void {
  const original = window.matchMedia.bind(window);
  vi.spyOn(window, 'matchMedia').mockImplementation((query: string) => {
    if (!query.includes('prefers-color-scheme')) {
      return original(query);
    }
    const answer: MediaQueryList = Object.assign(original(query), {
      matches: dark && query.includes('dark'),
    });
    return answer;
  });
}

beforeEach(() => {
  window.localStorage.removeItem(KEY);
});
afterEach(() => {
  vi.restoreAllMocks();
  document.documentElement.style.colorScheme = '';
});

describe('colour mode', () => {
  it('follows the OS colour scheme until the user chooses', () => {
    osPrefers(true);
    renderApp();

    expect(document.documentElement.style.colorScheme).toBe('dark');
    expect(screen.getByTestId('surface')).toHaveTextContent('#161B22');
    expect(screen.getByRole('button', { name: 'Chế độ tối' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
  });

  it('the header button switches and remembers the colour mode', async () => {
    osPrefers(false);
    const first = renderApp();
    const button = screen.getByRole('button', { name: 'Chế độ tối' });
    expect(button).toHaveAttribute('aria-pressed', 'false');
    expect(screen.getByTestId('surface')).toHaveTextContent('#FFFFFF');

    await userEvent.setup().click(button);

    expect(document.documentElement.style.colorScheme).toBe('dark');
    expect(screen.getByTestId('surface')).toHaveTextContent('#161B22');
    expect(window.localStorage.getItem(KEY)).toBe('dark');
    first.unmount();

    // next visit: the choice wins over the OS
    renderApp();
    expect(screen.getByRole('button', { name: 'Chế độ tối' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
  });

  it('keeps working when the browser blocks storage', async () => {
    osPrefers(true);
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new DOMException('blocked', 'SecurityError');
    });
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new DOMException('blocked', 'SecurityError');
    });
    renderApp();

    expect(document.documentElement.style.colorScheme).toBe('dark');
    await userEvent.setup().click(screen.getByRole('button', { name: 'Chế độ tối' }));
    // the choice still applies until the page is reloaded
    expect(document.documentElement.style.colorScheme).toBe('light');
  });
});
