import { QueryClient } from '@tanstack/react-query';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import { buildTree, subtreeIds } from '../api/unitTree';
import type { Unit } from '../api/useOrganization';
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

describe('CompaniesPage', () => {
  it('creates a company', async () => {
    const backend = orgBackend();
    server.use(...backend.handlers);
    const user = userEvent.setup();
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const router = createMemoryRouter(routes, { initialEntries: ['/to-chuc/cong-ty'] });
    render(
      <AppProviders queryClient={queryClient}>
        <RouterProvider router={router} />
      </AppProviders>,
    );

    expect(await screen.findByText('Công ty PIG')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Cơ cấu tổ chức' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Thêm công ty' }));
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Mã công ty'), 'HN2');
    await user.type(within(dialog).getByLabelText('Tên công ty'), 'Công ty Hà Nội 2');
    await user.type(within(dialog).getByLabelText('Tiền tố mã nhân viên'), 'hn');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    expect(await screen.findByText('Công ty Hà Nội 2')).toBeInTheDocument();
    expect(backend.companies.at(-1)).toMatchObject({
      employeeCodePrefix: 'HN',
      weeklyDaysOff: [6, 7],
      approvalReminderHours: 24,
    });
  });
});

describe('unit tree helpers', () => {
  const unit = (id: string, parentId: string | null): Unit => ({
    id,
    parentId,
    companyId: 'c',
    code: id,
    name: id,
    type: 'DEPARTMENT',
    version: 0,
  });
  const units = [unit('a', null), unit('b', 'a'), unit('c', 'b'), unit('d', null)];

  it('builds the tree and finds a subtree', () => {
    const tree = buildTree(units);

    expect(tree.map((n) => n.unit.id)).toEqual(['a', 'd']);
    expect(tree[0]?.children[0]?.children[0]?.unit.id).toBe('c');
    expect([...subtreeIds(units, 'b')].sort()).toEqual(['b', 'c']);
  });
});
