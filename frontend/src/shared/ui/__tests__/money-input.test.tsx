import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Button, Form } from 'antd';
import { describe, expect, it, vi } from 'vitest';
import { formatVnd, formatVndInput, MAX_VND, parseVnd } from '../money';
import { MoneyInput } from '../MoneyInput';

describe('money helpers (TASK-065)', () => {
  it('formats VND with dot thousands separators', () => {
    expect(formatVndInput(1500000)).toBe('1.500.000');
    expect(formatVndInput(0)).toBe('0');
    expect(formatVndInput(undefined)).toBe('');
    expect(formatVnd(1500000)).toBe('1.500.000 đ');
    expect(formatVnd(null)).toBe('—');
  });

  it('parses whatever the user typed or pasted into whole VND', () => {
    expect(parseVnd('1.500.000')).toBe(1500000);
    expect(parseVnd('1.500.000 ₫')).toBe(1500000);
    expect(parseVnd(' 2 000 000 đ ')).toBe(2000000);
    expect(parseVnd('1,500,000')).toBe(1500000);
    expect(parseVnd('')).toBeNull();
    expect(parseVnd('abc')).toBeNull();
    expect(parseVnd(undefined)).toBeNull();
  });

  it('keeps the limit inside a safe integer', () => {
    expect(Number.isSafeInteger(MAX_VND)).toBe(true);
  });
});

function Harness({ onFinish }: { onFinish: (v: { amount?: number }) => void }) {
  return (
    <Form onFinish={onFinish}>
      <Form.Item
        name="amount"
        label="Số tiền"
        rules={[
          { required: true, message: 'Bắt buộc' },
          { type: 'number', min: 1000, message: 'Tối thiểu 1.000' },
        ]}
      >
        <MoneyInput />
      </Form.Item>
      <Button htmlType="submit">Gửi</Button>
    </Form>
  );
}

describe('MoneyInput (TASK-065)', () => {
  it('shows grouped digits with the ₫ suffix and gives the form a number', async () => {
    const user = userEvent.setup();
    const onFinish = vi.fn();
    render(<Harness onFinish={onFinish} />);

    const input = screen.getByLabelText('Số tiền');
    await user.type(input, '1500000');
    expect(input).toHaveValue('1.500.000');
    expect(screen.getByText('₫')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Gửi' }));
    await waitFor(() => {
      expect(onFinish).toHaveBeenCalledWith({ amount: 1500000 });
    });
  });

  it('accepts a pasted amount with separators and currency sign', async () => {
    const user = userEvent.setup();
    const onFinish = vi.fn();
    render(<Harness onFinish={onFinish} />);

    const input = screen.getByLabelText('Số tiền');
    fireEvent.change(input, { target: { value: '2.000.000 ₫' } });
    await user.click(screen.getByRole('button', { name: 'Gửi' }));
    await waitFor(() => {
      expect(onFinish).toHaveBeenCalledWith({ amount: 2000000 });
    });
  });

  it('still validates required and minimum', async () => {
    const user = userEvent.setup();
    const onFinish = vi.fn();
    render(<Harness onFinish={onFinish} />);

    await user.click(screen.getByRole('button', { name: 'Gửi' }));
    expect(await screen.findByText('Bắt buộc')).toBeInTheDocument();

    await user.type(screen.getByLabelText('Số tiền'), '500');
    await user.click(screen.getByRole('button', { name: 'Gửi' }));
    expect(await screen.findByText('Tối thiểu 1.000')).toBeInTheDocument();
    expect(onFinish).not.toHaveBeenCalled();
  });
});
