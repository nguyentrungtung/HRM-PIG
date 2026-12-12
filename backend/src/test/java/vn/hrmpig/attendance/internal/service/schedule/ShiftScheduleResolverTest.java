package vn.hrmpig.attendance.internal.service.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.hrmpig.attendance.ShiftSpec;
import vn.hrmpig.attendance.internal.service.schedule.ShiftScheduleResolver.AssignmentRule;

/** Unit tests for {@link ShiftScheduleResolver} (US-19 AC1, AC2, BR-14). */
class ShiftScheduleResolverTest {

  private static final ShiftSpec DAY_SHIFT =
      new ShiftSpec(
          UUID.fromString("00000000-0000-7000-8000-000000000001"),
          "Hành chính",
          LocalTime.of(8, 0),
          LocalTime.of(17, 0),
          60,
          15,
          15);

  private static final ShiftSpec NIGHT_SHIFT =
      new ShiftSpec(
          UUID.fromString("00000000-0000-7000-8000-000000000002"),
          "Đêm",
          LocalTime.of(22, 0),
          LocalTime.of(6, 0),
          30,
          10,
          10);

  @Test
  void assignsOvernightPunchesToShiftStartDate() {
    LocalDateTime checkIn = LocalDateTime.of(2027, 3, 5, 21, 58);
    LocalDateTime checkOut = LocalDateTime.of(2027, 3, 6, 6, 3);

    assertThat(ShiftScheduleResolver.resolveWorkDate(NIGHT_SHIFT, checkIn))
        .contains(LocalDate.of(2027, 3, 5));
    assertThat(ShiftScheduleResolver.resolveWorkDate(NIGHT_SHIFT, checkOut))
        .contains(LocalDate.of(2027, 3, 5));
  }

  @Test
  void respectsNonOverlappingWindowBoundaries() {
    // Night shift 22:00-06:00 (8h) -> gap 16h -> margin min(4h, 8h) = 4h -> [18:00, next 10:00]
    assertThat(
            ShiftScheduleResolver.resolveWorkDate(
                NIGHT_SHIFT, LocalDateTime.of(2027, 3, 5, 17, 59)))
        .isEmpty();
    assertThat(
            ShiftScheduleResolver.resolveWorkDate(NIGHT_SHIFT, LocalDateTime.of(2027, 3, 6, 10, 0)))
        .contains(LocalDate.of(2027, 3, 5));
    assertThat(
            ShiftScheduleResolver.resolveWorkDate(NIGHT_SHIFT, LocalDateTime.of(2027, 3, 6, 18, 0)))
        .contains(LocalDate.of(2027, 3, 6));

    // Long shift 06:00-00:00 (18h) -> gap 6h -> margin min(4h, 3h) = 3h -> [03:00, next 03:00]
    ShiftSpec longShift =
        new ShiftSpec(
            UUID.randomUUID(), "Ca dài", LocalTime.of(6, 0), LocalTime.MIDNIGHT, 60, 5, 5);
    assertThat(
            ShiftScheduleResolver.resolveWorkDate(longShift, LocalDateTime.of(2027, 3, 6, 2, 30)))
        .contains(LocalDate.of(2027, 3, 5));
    assertThat(
            ShiftScheduleResolver.resolveWorkDate(longShift, LocalDateTime.of(2027, 3, 6, 3, 30)))
        .contains(LocalDate.of(2027, 3, 6));
  }

  @Test
  void employeeAssignmentOverridesUnitAndInheritsAncestorUnit() {
    UUID divisionId = UUID.randomUUID();
    UUID warehouseUnitId = UUID.randomUUID();
    UUID empX = UUID.randomUUID();
    UUID empY = UUID.randomUUID();
    List<UUID> ancestryLeafFirst = List.of(warehouseUnitId, divisionId);

    List<AssignmentRule> rules =
        List.of(
            AssignmentRule.forUnit(divisionId, DAY_SHIFT, LocalDate.of(2027, 1, 1), null),
            AssignmentRule.forEmployee(
                empX, NIGHT_SHIFT, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 31)));

    // AC2: X gets NIGHT_SHIFT on 02/03, DAY_SHIFT before 01/03; Y inherits DAY_SHIFT from division
    assertThat(
            ShiftScheduleResolver.resolveShift(
                empX, ancestryLeafFirst, LocalDate.of(2027, 3, 2), rules))
        .contains(NIGHT_SHIFT);
    assertThat(
            ShiftScheduleResolver.resolveShift(
                empX, ancestryLeafFirst, LocalDate.of(2027, 2, 28), rules))
        .contains(DAY_SHIFT);
    assertThat(
            ShiftScheduleResolver.resolveShift(
                empY, ancestryLeafFirst, LocalDate.of(2027, 3, 2), rules))
        .contains(DAY_SHIFT);
  }
}
