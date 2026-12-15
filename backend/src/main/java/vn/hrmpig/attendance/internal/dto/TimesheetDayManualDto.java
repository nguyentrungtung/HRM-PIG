package vn.hrmpig.attendance.internal.dto;

import java.time.Instant;
import java.util.List;

/**
 * The hand-set value of a day (TASK-036 AC17).
 *
 * @param codes one code per session, morning first
 * @param lateMinutes late minutes as set
 * @param earlyMinutes early minutes as set
 * @param reason why
 * @param byName who set it
 * @param at when
 */
public record TimesheetDayManualDto(
    List<String> codes,
    int lateMinutes,
    int earlyMinutes,
    String reason,
    String byName,
    Instant at) {}
