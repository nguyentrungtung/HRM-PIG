import { QueryClient, useQuery } from '@tanstack/react-query';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactElement } from 'react';
import { createMemoryRouter, Link, Outlet, RouterProvider } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { NavigationProgress } from '../NavigationProgress';

const SLOW_MS = 600;
const DATA_MS = 800;
const FAIL_MS = 400;
const MIN_MS = 300;

function later<T>(ms: number, value: () => T): Promise<T> {
  return new Promise<T>((resolve, reject) => {
    setTimeout(() => {
      try {
        resolve(value());
      } catch (error) {
        reject(error instanceof Error ? error : new Error(String(error)));
      }
    }, ms);
  });
}

function Frame(): ReactElement {
  return (
    <>
      <NavigationProgress />
      <Link to="/cham">chậm</Link>
      <Link to="/nhanh">nhanh</Link>
      <Link to="/du-lieu">dữ liệu</Link>
      <Link to="/loi">lỗi</Link>
      <Link to="/treo">treo</Link>
      <Link to="/?q=1">lọc</Link>
      <Outlet />
    </>
  );
}

function page(text: string) {
  return { Component: () => <p>{text}</p> };
}

/** First page: its data is already cached; "tải lại" refetches it in the background. */
function HomePage(): ReactElement {
  const query = useQuery({ queryKey: ['home'], queryFn: () => later(SLOW_MS, () => 'mới') });
  return (
    <>
      <p>trang đầu {query.data}</p>
      <button type="button" onClick={() => void query.refetch()}>
        tải lại
      </button>
    </>
  );
}

function DataPage(): ReactElement {
  const query = useQuery({ queryKey: ['data'], queryFn: () => later(DATA_MS, () => 'xong') });
  return <p>{query.data === undefined ? 'đang chờ' : `dữ liệu ${query.data}`}</p>;
}

function FailingPage(): ReactElement {
  const query = useQuery({
    queryKey: ['fail'],
    queryFn: () =>
      later<string>(FAIL_MS, () => {
        throw new Error('hỏng');
      }),
  });
  return <p>{query.isError ? 'trang lỗi' : 'đang chờ'}</p>;
}

/** Its first data never comes: the user leaves while it still loads. */
function HangingPage(): ReactElement {
  useQuery({ queryKey: ['hang'], queryFn: () => new Promise<string>(() => undefined) });
  return <p>đang treo</p>;
}

function renderFrame(): void {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false, staleTime: Infinity } },
  });
  client.setQueryData(['home'], 'cũ');
  const router = createMemoryRouter([
    {
      path: '/',
      element: <Frame />,
      children: [
        { index: true, element: <HomePage /> },
        { path: 'cham', lazy: () => later(SLOW_MS, () => page('trang chậm')) },
        { path: 'nhanh', lazy: () => Promise.resolve(page('trang nhanh')) },
        { path: 'du-lieu', element: <DataPage /> },
        { path: 'loi', element: <FailingPage /> },
        { path: 'treo', element: <HangingPage /> },
      ],
    },
  ]);
  render(
    <AppProviders queryClient={client}>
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

function bar(): HTMLElement | null {
  return screen.queryByRole('progressbar', { name: 'Đang tải trang' });
}

/** Fake clock: time moves only when a test moves it, so a duration check does not depend on the runner's speed. */
function useFakeClock(): void {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
}

async function tick(ms: number): Promise<void> {
  await act(() => vi.advanceTimersByTimeAsync(ms));
}

/** A plain click on a link (user-event waits on real timers, which the fake clock holds). */
function follow(name: string): void {
  fireEvent.click(screen.getByRole('link', { name }));
}

async function open(link: string): Promise<void> {
  await screen.findByText(/trang đầu/);
  await userEvent.setup().click(screen.getByRole('link', { name: link }));
}

describe('NavigationProgress', () => {
  afterEach(() => {
    vi.useRealTimers();
  });

  it('shows the bar as soon as the page changes', async () => {
    renderFrame();
    await open('chậm');

    await pause(50);
    expect(bar()).toBeInTheDocument();
    expect(await screen.findByText('trang chậm', {}, { timeout: 2 * SLOW_MS })).toBeInTheDocument();
    await waitFor(() => {
      expect(bar()).not.toBeInTheDocument();
    });
  });

  it('keeps the bar until the new page has its first data', async () => {
    renderFrame();
    await open('dữ liệu');

    await pause(500);
    expect(screen.getByText('đang chờ')).toBeInTheDocument();
    expect(bar()).toBeInTheDocument();
    expect(await screen.findByText('dữ liệu xong', {}, { timeout: DATA_MS })).toBeInTheDocument();
    await waitFor(() => {
      expect(bar()).not.toBeInTheDocument();
    });
  });

  it('stops the bar when the first data fails', async () => {
    renderFrame();
    await open('lỗi');

    expect(await screen.findByText('trang lỗi', {}, { timeout: 2 * FAIL_MS })).toBeInTheDocument();
    await waitFor(() => {
      expect(bar()).not.toBeInTheDocument();
    });
  });

  it('shows the bar for at least 300 ms', async () => {
    useFakeClock();
    renderFrame();
    await tick(0);

    follow('nhanh');
    await tick(0);
    expect(screen.getByText('trang nhanh')).toBeInTheDocument();
    await tick(MIN_MS - 10);
    expect(bar()).toBeInTheDocument();
    await tick(20);
    expect(bar()).not.toBeInTheDocument();
  });

  it('restarts the minimum for a new page picked while another still loads', async () => {
    useFakeClock();
    renderFrame();
    await tick(0);

    follow('chậm');
    await tick(MIN_MS + 100);
    expect(bar()).toBeInTheDocument();
    follow('nhanh');
    await tick(0);
    expect(screen.getByText('trang nhanh')).toBeInTheDocument();
    await tick(MIN_MS - 10);
    expect(bar()).toBeInTheDocument();
    await tick(20);
    expect(bar()).not.toBeInTheDocument();
  });

  it('does not wait for data a page left behind', async () => {
    useFakeClock();
    renderFrame();
    await tick(0);

    follow('treo');
    await tick(0);
    expect(screen.getByText('đang treo')).toBeInTheDocument();
    follow('nhanh');
    await tick(0);
    expect(screen.getByText('trang nhanh')).toBeInTheDocument();
    await tick(MIN_MS + 10);
    expect(bar()).not.toBeInTheDocument();
  });

  it('shows nothing on the first page', async () => {
    renderFrame();
    await screen.findByText(/trang đầu/);

    await pause(400);
    expect(bar()).not.toBeInTheDocument();
  });

  it('shows nothing for a background refetch or a query string change', async () => {
    renderFrame();
    await screen.findByText('trang đầu cũ');
    const user = userEvent.setup();

    await user.click(screen.getByRole('button', { name: 'tải lại' }));
    await pause(100);
    expect(bar()).not.toBeInTheDocument();
    expect(
      await screen.findByText('trang đầu mới', {}, { timeout: 2 * SLOW_MS }),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('link', { name: 'lọc' }));
    await pause(100);
    expect(bar()).not.toBeInTheDocument();
  });
});
