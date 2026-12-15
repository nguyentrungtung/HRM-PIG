export { formatVnd } from '../../../shared/ui/money';

/** Formats an ISO instant or YYYY-MM-DD date string to DD/MM/YYYY. */
export function formatDate(value: string | undefined | null): string {
  if (!value) return '—';
  const [year, month, day] = value.slice(0, 10).split('-');
  if (!year || !month || !day) return value;
  return `${day}/${month}/${year}`;
}
