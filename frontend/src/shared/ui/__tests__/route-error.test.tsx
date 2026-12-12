import { render, screen, waitFor } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { RouteError } from '../RouteError';
import { reloadPage } from '../reloadPage';

vi.mock('../reloadPage', () => ({ reloadPage: vi.fn() }));
const reload = vi.mocked(reloadPage);

function renderFailing(error: Error) {
  const router = createMemoryRouter([
    {
      path: '/',
      errorElement: <RouteError />,
      lazy: () => Promise.reject(error),
    },
  ]);
  return render(
    <AppProviders>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

beforeEach(() => {
  sessionStorage.clear();
  reload.mockReset();
});

describe('RouteError', () => {
  it('reloads once when a page chunk of an older build is gone', async () => {
    renderFailing(new TypeError('Failed to fetch dynamically imported module: /assets/x.js'));

    await screen.findByRole('alert');
    await waitFor(() => {
      expect(reload).toHaveBeenCalledTimes(1);
    });

    renderFailing(new TypeError('Failed to fetch dynamically imported module: /assets/x.js'));
    await screen.findAllByRole('alert');
    expect(reload).toHaveBeenCalledTimes(1);
  });

  it('only shows the message for other errors', async () => {
    renderFailing(new Error('boom'));

    expect(await screen.findByRole('alert')).toHaveTextContent('Đã có lỗi xảy ra');
    expect(reload).not.toHaveBeenCalled();
  });
});
