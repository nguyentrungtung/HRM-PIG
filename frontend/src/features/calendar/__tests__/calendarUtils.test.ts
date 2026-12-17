import { describe, expect, it } from 'vitest';
import { ApiError } from '../../../shared/api/client';
import {
  calendarErrorKey,
  type CalendarEventDetail,
  type CalendarOccurrence,
} from '../api/useCalendarApi';
import {
  buildMoveRequest,
  canDragOccurrence,
  computeMovedSchedule,
  formatHourLabel,
  isAllDayBannerItem,
  isNoOpMove,
  vnHour,
  vnTodayKey,
} from '../components/calendarUtils';

const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';

function makeOccurrence(overrides: Partial<CalendarOccurrence> = {}): CalendarOccurrence {
  return {
    occurrenceKey: 'ev-1:1',
    eventId: 'ev-1',
    referenceId: 'ev-1',
    sourceType: 'COMPANY_EVENT',
    title: 'Giao ban',
    description: null,
    location: 'Phòng A',
    startAt: '2026-03-15T02:00:00.000Z',
    endAt: '2026-03-15T03:00:00.000Z',
    allDay: false,
    recurrenceRule: 'NONE',
    remindMinutesBefore: 15,
    editable: true,
    ...overrides,
  };
}

function makeDetail(overrides: Partial<CalendarEventDetail> = {}): CalendarEventDetail {
  return {
    id: 'ev-1',
    companyId: COMPANY_ID,
    scope: 'COMPANY',
    ownerAccountId: 'acc-1',
    title: 'Giao ban',
    description: 'Chi tiết',
    location: 'Phòng A',
    startAt: '2026-03-15T02:00:00.000Z',
    endAt: '2026-03-15T03:00:00.000Z',
    allDay: false,
    recurrenceRule: 'NONE',
    recurrenceUntil: null,
    remindMinutesBefore: 15,
    audienceType: 'TARGETED',
    units: [{ id: 'u-1', name: 'Phòng Kho' }],
    employees: [{ id: 'e-1', name: 'Nguyễn Văn A' }],
    editable: true,
    version: 3,
    ...overrides,
  };
}

describe('calendarUtils (TASK-086)', () => {
  it('computes timezone-safe drag moves across single, multi-day, all-day, and recurring events (TC-04)', () => {
    // VN midnight boundary: 2026-03-14T17:00:00Z is 2026-03-15 00:00 VN
    expect(vnTodayKey(new Date('2026-03-14T17:00:00.000Z'))).toBe('2026-03-15');
    expect(vnTodayKey(new Date('2026-03-14T16:59:59.000Z'))).toBe('2026-03-14');
    expect(vnHour('2026-03-15T02:30:00.000Z')).toBe(9);
    expect(formatHourLabel(7)).toBe('07:00');

    // Single timed event moved +3 days in Month view preserves VN time and duration
    const singleOcc = makeOccurrence();
    const singleDetail = makeDetail();
    const movedSingle = computeMovedSchedule(
      singleDetail,
      { item: singleOcc, sourceDateKey: '2026-03-15' },
      { dateKey: '2026-03-18' },
    );
    expect(movedSingle).toEqual({
      startAt: '2026-03-18T02:00:00.000Z',
      endAt: '2026-03-18T03:00:00.000Z',
      allDay: false,
      recurrenceUntil: null,
      changed: true,
    });

    // Multi-day event dragged from its 2nd day (Mar 16) to Mar 18 shifts whole span by +2 days
    const multiDetail = makeDetail({
      startAt: '2026-03-15T02:00:00.000Z',
      endAt: '2026-03-17T10:00:00.000Z',
    });
    const multiOcc = makeOccurrence({
      startAt: multiDetail.startAt,
      endAt: multiDetail.endAt,
    });
    expect(isAllDayBannerItem(multiOcc)).toBe(true);
    const movedMulti = computeMovedSchedule(
      multiDetail,
      { item: multiOcc, sourceDateKey: '2026-03-16' },
      { dateKey: '2026-03-18' },
    );
    expect(movedMulti.startAt).toBe('2026-03-17T02:00:00.000Z');
    expect(movedMulti.endAt).toBe('2026-03-19T10:00:00.000Z');
    expect(movedMulti.changed).toBe(true);

    // All-day event moved -1 day keeps 00:00..23:59:59 VN bounds
    const allDayDetail = makeDetail({
      startAt: '2026-03-14T17:00:00.000Z',
      endAt: '2026-03-15T16:59:59.000Z',
      allDay: true,
    });
    const allDayOcc = makeOccurrence({
      startAt: allDayDetail.startAt,
      endAt: allDayDetail.endAt,
      allDay: true,
    });
    const movedAllDay = computeMovedSchedule(
      allDayDetail,
      { item: allDayOcc, sourceDateKey: '2026-03-15' },
      { dateKey: '2026-03-14' },
    );
    expect(movedAllDay.startAt).toBe('2026-03-13T17:00:00.000Z');
    expect(movedAllDay.endAt).toBe('2026-03-14T16:59:59.000Z');
    expect(movedAllDay.allDay).toBe(true);

    // Recurring event: dragging 2nd occurrence (Mar 22) to Mar 24 shifts master start/end AND recurrenceUntil by +2 days
    const recurringDetail = makeDetail({
      startAt: '2026-03-15T02:00:00.000Z',
      endAt: '2026-03-15T03:00:00.000Z',
      recurrenceRule: 'WEEKLY',
      recurrenceUntil: '2026-04-05',
    });
    const recurringOcc = makeOccurrence({
      startAt: '2026-03-22T02:00:00.000Z',
      endAt: '2026-03-22T03:00:00.000Z',
      recurrenceRule: 'WEEKLY',
    });
    const movedRecurring = computeMovedSchedule(
      recurringDetail,
      { item: recurringOcc, sourceDateKey: '2026-03-22' },
      { dateKey: '2026-03-24' },
    );
    expect(movedRecurring.startAt).toBe('2026-03-17T02:00:00.000Z');
    expect(movedRecurring.endAt).toBe('2026-03-17T03:00:00.000Z');
    expect(movedRecurring.recurrenceUntil).toBe('2026-04-07');

    // Timed event dropped onto Week/Day hour slot shifts day & hour preserving minutes
    const halfPastDetail = makeDetail({
      startAt: '2026-03-15T02:30:00.000Z', // 09:30 VN
      endAt: '2026-03-15T03:30:00.000Z', // 10:30 VN
    });
    const halfPastOcc = makeOccurrence({
      startAt: halfPastDetail.startAt,
      endAt: halfPastDetail.endAt,
    });
    const movedSlot = computeMovedSchedule(
      halfPastDetail,
      { item: halfPastOcc, sourceDateKey: '2026-03-15' },
      { dateKey: '2026-03-16', hour: 14 },
    );
    expect(movedSlot.startAt).toBe('2026-03-16T07:30:00.000Z'); // 14:30 VN
    expect(movedSlot.endAt).toBe('2026-03-16T08:30:00.000Z'); // 15:30 VN

    // Timed -> All-day strip and All-day -> Hour slot conversions
    const timedToAllDay = computeMovedSchedule(
      singleDetail,
      { item: singleOcc, sourceDateKey: '2026-03-15' },
      { dateKey: '2026-03-16', allDay: true },
    );
    expect(timedToAllDay.allDay).toBe(true);
    expect(timedToAllDay.startAt).toBe('2026-03-15T17:00:00.000Z');
    expect(timedToAllDay.endAt).toBe('2026-03-16T16:59:59.000Z');

    const allDayToHour = computeMovedSchedule(
      allDayDetail,
      { item: allDayOcc, sourceDateKey: '2026-03-15' },
      { dateKey: '2026-03-15', hour: 23 },
    );
    expect(allDayToHour.allDay).toBe(false);
    expect(allDayToHour.startAt).toBe('2026-03-15T16:00:00.000Z'); // 23:00 VN
    expect(allDayToHour.endAt).toBe('2026-03-15T16:59:00.000Z'); // 23:59 VN

    // No-op detection
    expect(
      isNoOpMove({ item: singleOcc, sourceDateKey: '2026-03-15' }, { dateKey: '2026-03-15' }),
    ).toBe(true);
    expect(
      isNoOpMove(
        { item: singleOcc, sourceDateKey: '2026-03-15' },
        { dateKey: '2026-03-15', hour: 9 },
      ),
    ).toBe(true);
    expect(
      isNoOpMove(
        { item: singleOcc, sourceDateKey: '2026-03-15' },
        { dateKey: '2026-03-15', hour: 10 },
      ),
    ).toBe(false);

    // buildMoveRequest preserves version, audience, units, employees
    const req = buildMoveRequest(singleDetail, movedSingle);
    expect(req.version).toBe(3);
    expect(req.audienceType).toBe('TARGETED');
    expect(req.unitIds).toEqual(['u-1']);
    expect(req.employeeIds).toEqual(['e-1']);
    expect(req.startAt).toBe('2026-03-18T02:00:00.000Z');
  });

  it('enforces draggability rules per layer and CALENDAR:UPDATE permission', () => {
    expect(canDragOccurrence(makeOccurrence({ sourceType: 'PERSONAL_EVENT' }), false)).toBe(true);
    expect(canDragOccurrence(makeOccurrence({ sourceType: 'COMPANY_EVENT' }), true)).toBe(true);
    expect(canDragOccurrence(makeOccurrence({ sourceType: 'COMPANY_EVENT' }), false)).toBe(false);
    expect(
      canDragOccurrence(makeOccurrence({ sourceType: 'MEETING', editable: false }), true),
    ).toBe(false);
    expect(
      canDragOccurrence(
        makeOccurrence({ sourceType: 'HOLIDAY', eventId: null, editable: false }),
        true,
      ),
    ).toBe(false);
    expect(calendarErrorKey(new ApiError(409, 'CAL_EVENT_MANAGED_BY_BOOKING'))).toBe(
      'calendar.errors.managedByBooking',
    );
  });
});
