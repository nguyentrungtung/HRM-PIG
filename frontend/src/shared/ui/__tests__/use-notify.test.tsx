import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Button } from 'antd';
import type { ReactElement } from 'react';
import { describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { useNotify } from '../useNotify';

function SaveButton(): ReactElement {
  const notify = useNotify();
  return (
    <Button
      onClick={() => {
        notify.success('employee.form.created', { code: 'PIG00001' });
      }}
    >
      save
    </Button>
  );
}

describe('useNotify', () => {
  it('shows a translated success toast', async () => {
    render(
      <AppProviders>
        <SaveButton />
      </AppProviders>,
    );

    await userEvent.setup().click(screen.getByRole('button', { name: 'save' }));

    expect(await screen.findByText(/PIG00001/)).toBeInTheDocument();
  });
});
