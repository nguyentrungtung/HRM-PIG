import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactElement } from 'react';
import { createMemoryRouter, Link, Outlet, RouterProvider } from 'react-router';
import { describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { NavigationProgress } from '../NavigationProgress';

const SLOW_MS = 600;

function Frame(): ReactElement {
  return (
    <>
      <NavigationProgress />
      <Link to="/cham">chậm</Link>
      <Link to="/nhanh">nhanh</Link>
      <Outlet />
    </>
  );
}

function page(text: string) {
  return { Component: () => <p>{text}</p> };
}

function renderFrame(): void {
  const router = createMemoryRouter([
    {
      path: '/',
      element: <Frame />,
      children: [
        { index: true, element: <p>trang đầu</p> },
        {
          path: 'cham',
          lazy: () =>
            new Promise<ReturnType<typeof page>>((resolve) => {
              setTimeout(() => {
                resolve(page('trang chậm'));
              }, SLOW_MS);
            }),
        },
        { path: 'nhanh', lazy: () => Promise.resolve(page('trang nhanh')) },
      ],
    },
  ]);
  render(
    <AppProviders>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

async function pause(ms: number): Promise<void> {
  await act(
    () =>
      new Promise<void>((resolve) => {
        setTimeout(resolve, ms);
      }),
  );
}

describe('NavigationProgress', () => {
  it('shows the bar while a slow page loads', async () => {
    renderFrame();
    await screen.findByText('trang đầu');

    await userEvent.setup().click(screen.getByRole('link', { name: 'chậm' }));

    // not before the 200 ms delay …
    await pause(100);
    expect(screen.queryByRole('progressbar')).not.toBeInTheDocument();
    // … but well before the page arrives
    expect(
      await screen.findByRole('progressbar', { name: 'Đang tải trang' }, { timeout: SLOW_MS }),
    ).toBeInTheDocument();
    expect(await screen.findByText('trang chậm', {}, { timeout: 2 * SLOW_MS })).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.queryByRole('progressbar')).not.toBeInTheDocument();
    });
  });

  it('shows nothing for a fast navigation', async () => {
    renderFrame();
    await screen.findByText('trang đầu');

    await userEvent.setup().click(screen.getByRole('link', { name: 'nhanh' }));

    expect(await screen.findByText('trang nhanh')).toBeInTheDocument();
    await pause(300);
    expect(screen.queryByRole('progressbar')).not.toBeInTheDocument();
  });
});
