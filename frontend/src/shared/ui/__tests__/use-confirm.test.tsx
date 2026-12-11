import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Button } from 'antd';
import type { ReactElement } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { useConfirm } from '../useConfirm';

function DeleteButton({ onConfirm }: { onConfirm: () => Promise<unknown> }): ReactElement {
  const confirm = useConfirm();
  return (
    <Button
      onClick={() => {
        confirm({
          title: 'Xoá vai trò "Kế toán"?',
          description: 'Người đang giữ vai trò này sẽ mất các quyền của nó.',
          confirmText: 'Xoá',
          onConfirm,
        });
      }}
    >
      open
    </Button>
  );
}

function setup(onConfirm: () => Promise<unknown>) {
  const user = userEvent.setup();
  render(
    <AppProviders>
      <DeleteButton onConfirm={onConfirm} />
    </AppProviders>,
  );
  return {
    user,
    open: async (): Promise<HTMLElement> => {
      await user.click(screen.getByRole('button', { name: 'open' }));
      return screen.findByRole('dialog', { name: 'Xoá vai trò "Kế toán"?' });
    },
  };
}

function confirmButton(dialog: HTMLElement): HTMLElement {
  return within(dialog).getByRole('button', { name: /Xoá/ });
}

async function closed(): Promise<void> {
  await waitFor(() => {
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });
}

describe('useConfirm', () => {
  it('opens a dialog with a red confirm button and focus on cancel', async () => {
    const onConfirm = vi.fn(() => Promise.resolve());
    const { open } = setup(onConfirm);

    const dialog = await open();

    expect(
      within(dialog).getByText('Người đang giữ vai trò này sẽ mất các quyền của nó.'),
    ).toBeInTheDocument();
    expect(confirmButton(dialog)).toHaveClass('ant-btn-dangerous');
    await waitFor(() => {
      expect(within(dialog).getByRole('button', { name: 'Huỷ' })).toHaveFocus();
    });
    expect(onConfirm).not.toHaveBeenCalled();
  });

  it('does nothing when cancelled', async () => {
    const onConfirm = vi.fn(() => Promise.resolve());
    const { user, open } = setup(onConfirm);

    const dialog = await open();
    await user.click(within(dialog).getByRole('button', { name: 'Huỷ' }));

    await closed();
    expect(onConfirm).not.toHaveBeenCalled();
  });

  it('does nothing when escape is pressed', async () => {
    const onConfirm = vi.fn(() => Promise.resolve());
    const { user, open } = setup(onConfirm);

    await open();
    await user.keyboard('{Escape}');

    await closed();
    expect(onConfirm).not.toHaveBeenCalled();
  });

  it('keeps the confirm button busy until the action settles', async () => {
    let finish: () => void = () => undefined;
    const onConfirm = vi.fn(
      () =>
        new Promise<void>((resolve) => {
          finish = resolve;
        }),
    );
    const { user, open } = setup(onConfirm);

    const dialog = await open();
    await user.click(confirmButton(dialog));
    await waitFor(() => {
      expect(confirmButton(dialog)).toHaveClass('ant-btn-loading');
    });
    await user.click(confirmButton(dialog));
    expect(onConfirm).toHaveBeenCalledTimes(1);

    finish();
    await closed();
  });

  it('closes the dialog when the action fails', async () => {
    const onConfirm = vi.fn(() => Promise.reject(new Error('409')));
    const { user, open } = setup(onConfirm);

    const dialog = await open();
    await user.click(confirmButton(dialog));

    await closed();
    expect(onConfirm).toHaveBeenCalledTimes(1);
  });

  it('closes the dialog when the page that opened it goes away', async () => {
    const onConfirm = vi.fn(() => Promise.resolve());
    const user = userEvent.setup();
    const view = render(
      <AppProviders>
        <DeleteButton onConfirm={onConfirm} />
      </AppProviders>,
    );
    await user.click(screen.getByRole('button', { name: 'open' }));
    await screen.findByRole('dialog');

    view.rerender(
      <AppProviders>
        <p>another page</p>
      </AppProviders>,
    );

    await closed();
    expect(onConfirm).not.toHaveBeenCalled();
  });
});
