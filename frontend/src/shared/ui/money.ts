/**
 * Vietnamese đồng (VND) amounts: whole numbers, thousands grouped with a dot (`1.500.000`).
 * Shared by every money input and money column (TASK-065).
 */

/** Largest amount an input accepts: 999.999.999.999.999 đ, inside int64 and a safe JS integer. */
export const MAX_VND = 999_999_999_999_999;

const groupFormatter = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 });

/** Groups the digits of an amount for an input (`1500000` → `1.500.000`); empty stays empty. */
export function formatVndInput(value: number | string | null | undefined): string {
  if (value === null || value === undefined || value === '') return '';
  const amount = typeof value === 'number' ? value : parseVnd(value);
  return amount === null ? '' : groupFormatter.format(amount);
}

/**
 * Reads what was typed or pasted (`1.500.000 ₫`, `1,500,000`, `2 000 000 đ`) as whole VND:
 * every non-digit is dropped. Nothing left → `null`.
 */
export function parseVnd(text: string | null | undefined): number | null {
  const digits = (text ?? '').replace(/\D/g, '');
  return digits === '' ? null : Number(digits);
}

/** An amount for display, with the currency (`1.500.000 đ`); missing shows a dash. */
export function formatVnd(amount: number | null | undefined): string {
  if (amount === undefined || amount === null) return '—';
  return `${groupFormatter.format(amount)} đ`;
}
