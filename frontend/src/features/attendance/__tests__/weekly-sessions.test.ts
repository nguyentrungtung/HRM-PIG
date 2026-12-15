import { describe, expect, it } from 'vitest';
import {
  DEFAULT_WEEK,
  fromSessions,
  toSessions,
  type WeekPlan,
} from '../components/weeklySessions';

describe('weekly sessions (TASK-036 AC23, AC26)', () => {
  it('turns an office week with Saturday morning into 11 sessions', () => {
    const plan: WeekPlan = {
      morning: ['08:30', '12:00'],
      afternoon: ['13:30', '17:30'],
      days: ['FULL', 'FULL', 'FULL', 'FULL', 'FULL', 'MORNING', 'OFF'],
    };

    const sessions = toSessions(plan);

    expect(sessions).toHaveLength(11);
    expect(sessions.filter((s) => s.isoDow === 6)).toEqual([
      { isoDow: 6, kind: 'MORNING', start: '08:30', end: '12:00' },
    ]);
    expect(sessions.some((s) => s.isoDow === 7)).toBe(false);
  });

  it('reads sessions back into the same plan', () => {
    const plan: WeekPlan = {
      morning: ['07:30', '11:30'],
      afternoon: ['13:00', '17:30'],
      days: ['FULL', 'FULL', 'FULL', 'FULL', 'FULL', 'FULL', 'AFTERNOON'],
    };

    expect(fromSessions(toSessions(plan))).toEqual(plan);
  });

  it('has no plan for a legacy shift without sessions', () => {
    expect(fromSessions([])).toBeUndefined();
    expect(DEFAULT_WEEK.days[5]).toBe('MORNING');
  });
});
