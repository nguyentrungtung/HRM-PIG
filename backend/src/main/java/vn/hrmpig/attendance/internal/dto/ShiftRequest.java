package vn.hrmpig.attendance.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;

/**
 * Payload to create or update a work shift (US-19, BR-14).
 *
 * @param name display name
 * @param startTime start time (HH:mm)
 * @param endTime end time (HH:mm)
 * @param breakMinutes break duration in minutes (0..720)
 * @param lateGraceMinutes late grace in minutes (0..120)
 * @param earlyLeaveGraceMinutes early-leave grace in minutes (0..120)
 * @param version optimistic-lock version (required on update)
 */
public record ShiftRequest(
    @NotBlank @Size(max = 120) String name,
    @NotNull LocalTime startTime,
    @NotNull LocalTime endTime,
    @Min(0) @Max(720) int breakMinutes,
    @Min(0) @Max(120) int lateGraceMinutes,
    @Min(0) @Max(120) int earlyLeaveGraceMinutes,
    Long version) {}
