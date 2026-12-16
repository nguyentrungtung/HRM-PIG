package vn.hrmpig.attendance.internal.dto;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.attendance.ShiftSession;

/**
 * Work shift response (US-19).
 *
 * @param id shift id
 * @param companyId company
 * @param name display name
 * @param startTime start time
 * @param endTime end time
 * @param breakMinutes break minutes
 * @param lateGraceMinutes late grace minutes
 * @param earlyLeaveGraceMinutes early-leave grace minutes
 * @param overnight true when {@code endTime < startTime}
 * @param sessions effective weekly sessions; empty for a legacy shift
 * @param version optimistic-lock version
 */
public record ShiftResponse(
    UUID id,
    UUID companyId,
    String name,
    LocalTime startTime,
    LocalTime endTime,
    int breakMinutes,
    int lateGraceMinutes,
    int earlyLeaveGraceMinutes,
    boolean overnight,
    List<ShiftSession> sessions,
    long version) {}
