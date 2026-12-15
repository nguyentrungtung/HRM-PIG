import type { components } from '../../../shared/api/schema';

export type ShiftSession = components['schemas']['ShiftSession'];

/** What a weekday works: nothing, one half, or both halves. */
export type DayPlan = 'OFF' | 'MORNING' | 'AFTERNOON' | 'FULL';

/** A week of a shift: shared morning / afternoon hours and the plan of each weekday (Mon..Sun). */
export interface WeekPlan {
  morning: [string, string];
  afternoon: [string, string];
  days: DayPlan[];
}

/** Office default: Mon–Fri both halves, Saturday morning only, Sunday off (TASK-036 AC23). */
export const DEFAULT_WEEK: WeekPlan = {
  morning: ['08:30', '12:00'],
  afternoon: ['13:30', '17:30'],
  days: ['FULL', 'FULL', 'FULL', 'FULL', 'FULL', 'MORNING', 'OFF'],
};

/** Expands a week plan into the API sessions, morning first. */
export function toSessions(plan: WeekPlan): ShiftSession[] {
  const sessions: ShiftSession[] = [];
  plan.days.forEach((day, index) => {
    const isoDow = index + 1;
    if (day === 'MORNING' || day === 'FULL') {
      sessions.push({ isoDow, kind: 'MORNING', start: plan.morning[0], end: plan.morning[1] });
    }
    if (day === 'AFTERNOON' || day === 'FULL') {
      sessions.push({
        isoDow,
        kind: 'AFTERNOON',
        start: plan.afternoon[0],
        end: plan.afternoon[1],
      });
    }
  });
  return sessions;
}

const hhmm = (value: string): string => value.slice(0, 5);

/** Reads API sessions back into a plan; `undefined` for a legacy shift without sessions. */
export function fromSessions(sessions: readonly ShiftSession[]): WeekPlan | undefined {
  if (sessions.length === 0) {
    return undefined;
  }
  const morning = sessions.find((s) => s.kind === 'MORNING');
  const afternoon = sessions.find((s) => s.kind === 'AFTERNOON');
  const days = Array.from({ length: 7 }, (_, index): DayPlan => {
    const kinds = new Set(sessions.filter((s) => s.isoDow === index + 1).map((s) => s.kind));
    if (kinds.has('FULL') || (kinds.has('MORNING') && kinds.has('AFTERNOON'))) {
      return 'FULL';
    }
    if (kinds.has('MORNING')) {
      return 'MORNING';
    }
    return kinds.has('AFTERNOON') ? 'AFTERNOON' : 'OFF';
  });
  return {
    morning: morning ? [hhmm(morning.start), hhmm(morning.end)] : DEFAULT_WEEK.morning,
    afternoon: afternoon ? [hhmm(afternoon.start), hhmm(afternoon.end)] : DEFAULT_WEEK.afternoon,
    days,
  };
}
