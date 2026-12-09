import { QueryClient } from '@tanstack/react-query';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import { orgBackend } from './orgBackend';

const server = setupServer();

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  server.resetHandlers();
});
afterAll(() => {
  server.close();
});

function renderTree() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: ['/to-chuc'] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

describe('OrgTreePage', () => {
  it('adds a unit under the selected parent and shows duplicate code error', async () => {
    const backend = orgBackend();
    server.use(...backend.handlers);
    const user = userEvent.setup();
    renderTree();

    await user.click(await screen.findByText('Hà Nội (HN)'));
    await user.click(screen.getByRole('button', { name: 'Thêm đơn vị dưới "Hà Nội"' }));
    let dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Tên đơn vị'), 'Kế toán');
    await user.type(within(dialog).getByLabelText('Mã đơn vị'), 'KT');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    expect(await screen.findByText('Kế toán (KT)')).toBeInTheDocument();
    expect(backend.units.find((u) => u.code === 'KT')?.parentId).toBe(backend.units[0]?.id);

    await user.click(screen.getByRole('button', { name: 'Thêm đơn vị dưới "Hà Nội"' }));
    dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Tên đơn vị'), 'Kế toán 2');
    await user.type(within(dialog).getByLabelText('Mã đơn vị'), 'kt');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    expect(await within(dialog).findByText('Mã đơn vị đã tồn tại')).toBeInTheDocument();
  });

  it('shows employee count when delete is refused', async () => {
    server.use(...orgBackend({ employeesInUnit: 3 }).handlers);
    const user = userEvent.setup();
    renderTree();

    await user.click(await screen.findByText('Hà Nội (HN)'));
    await user.click(screen.getByRole('button', { name: 'Xoá' }));
    const confirm = await screen.findByRole('tooltip');
    await user.click(within(confirm).getByRole('button', { name: 'Xoá' }));

    expect(await screen.findByText('Không xoá được: đơn vị còn 3 nhân viên')).toBeInTheDocument();
  });
});
