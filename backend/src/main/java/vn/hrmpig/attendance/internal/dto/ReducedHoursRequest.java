package vn.hrmpig.attendance.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.attendance.internal.entity.ReducedHours;

/**
 * Legal reduced hours to record (TASK-036 Q16).
 *
 * @param employeeId the employee
 * @param kind nursing or menstruation
 * @param fromDate first day
 * @param toDate last day
 * @param minutes minutes a day
 * @param note free note
 */
public record ReducedHoursRequest(
    @NotNull UUID employeeId,
    @NotNull ReducedHours.Kind kind,
    @NotNull LocalDate fromDate,
    @NotNull LocalDate toDate,
    @Min(1) @Max(120) int minutes,
    @Size(max = 500) String note) {}
