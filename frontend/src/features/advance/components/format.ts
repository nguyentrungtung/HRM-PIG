const vndFormatter = new Intl.NumberFormat('vi-VN');

/** Formats a VND integer amount for display (e.g. `1.500.000 đ`). */
export function formatVnd(amount: number | undefined | null): string {
  if (amount === undefined || amount === null) return '—';
  return `${vndFormatter.format(amount)} đ`;
}

/** Formats an ISO instant or YYYY-MM-DD date string to DD/MM/YYYY. */
export function formatDate(value: string | undefined | null): string {
  if (!value) return '—';
  const [year, month, day] = value.slice(0, 10).split('-');
  if (!year || !month || !day) return value;
  return `${day}/${month}/${year}`;
}
