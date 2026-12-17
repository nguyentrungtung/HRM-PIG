import { describe, expect, it } from 'vitest';
import { isBookableDay, isPastSlot, vnToday } from '../components/roomTime';

// 2026-03-01 23:30 UTC is already 2026-03-02 06:30 in Vietnam.
const NOW = new Date('2026-03-01T23:30:00Z');

describe('roomTime', () => {
  it('takes today in Vietnam time, not the browser zone', () => {
    expect(vnToday(NOW)).toBe('2026-03-02');
  });

  it('allows today up to 90 days ahead only', () => {
    expect(isBookableDay('2026-03-01', NOW)).toBe(false);
    expect(isBookableDay('2026-03-02', NOW)).toBe(true);
    expect(isBookableDay('2026-05-31', NOW)).toBe(true);
    expect(isBookableDay('2026-06-01', NOW)).toBe(false);
  });

  it('locks slots that have started', () => {
    expect(isPastSlot('2026-03-02', '06:30', NOW)).toBe(true);
    expect(isPastSlot('2026-03-02', '06:45', NOW)).toBe(false);
  });
});
