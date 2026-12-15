package vn.hrmpig.attendance.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.attendance.internal.entity.ReducedHours;

/**
 * Recorded legal reduced hours (TASK-036 Q16).
 *
 * @param id entry id
 * @param employeeId the employee
 * @param employeeCode employee code
 * @param fullName full name
 * @param kind nursing or menstruation
 * @param fromDate first day
 * @param toDate last day
 * @param minutes minutes a day
 * @param note free note
 */
public record ReducedHoursResponse(
    UUID id,
    UUID employeeId,
    String employeeCode,
    String fullName,
    ReducedHours.Kind kind,
    LocalDate fromDate,
    LocalDate toDate,
    int minutes,
    String note) {}
