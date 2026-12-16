package vn.hrmpig.attendance.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.attendance.internal.entity.Holiday;

/**
 * Company holiday response (US-19).
 *
 * @param id holiday id
 * @param companyId company
 * @param holidayDate calendar date
 * @param name display name
 * @param kind public holiday or compensatory day off (AC31)
 * @param version optimistic-lock version
 */
public record HolidayResponse(
    UUID id, UUID companyId, LocalDate holidayDate, String name, Holiday.Kind kind, long version) {}
