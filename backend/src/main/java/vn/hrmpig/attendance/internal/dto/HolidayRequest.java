package vn.hrmpig.attendance.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Payload to create or update a company holiday (US-19, BR-15).
 *
 * @param holidayDate calendar date of the holiday
 * @param name display name
 * @param version optimistic-lock version (required on update)
 */
public record HolidayRequest(
    @NotNull LocalDate holidayDate, @NotBlank @Size(max = 200) String name, Long version) {}
