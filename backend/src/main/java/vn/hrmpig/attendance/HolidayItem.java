package vn.hrmpig.attendance;

import java.time.LocalDate;
import java.util.UUID;

/** Holiday entry exposed to downstream modules such as calendar (BR-36). */
public record HolidayItem(UUID id, LocalDate date, String name, String kind) {}
