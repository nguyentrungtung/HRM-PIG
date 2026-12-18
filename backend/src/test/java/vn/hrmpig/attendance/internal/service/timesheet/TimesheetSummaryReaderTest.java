package vn.hrmpig.attendance.internal.service.timesheet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.hrmpig.attendance.EmployeeTimesheetSummary;
import vn.hrmpig.attendance.internal.dto.AttendanceSymbolDto;
import vn.hrmpig.attendance.internal.dto.TimesheetDayDto;
import vn.hrmpig.attendance.internal.dto.TimesheetResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetRowResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetTotalsDto;
import vn.hrmpig.attendance.internal.entity.Timesheet;
import vn.hrmpig.attendance.internal.repository.TimesheetRepository;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.StoredDay;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetRule.OvertimeRates;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetRule.StandardDays;

/**
 * Unit tests for {@link TimesheetSummaryReader} historical snapshot & shrunk-bucket safety (AC1).
 */
class TimesheetSummaryReaderTest {

  private static final UUID GROUP_ID = UUID.randomUUID();
  private static final UUID COMPANY_ID = UUID.randomUUID();
  private static final UUID EMP_ID = UUID.randomUUID();
  private static final YearMonth MONTH = YearMonth.of(2026, 6);

  private TimesheetRepository timesheets;
  private TimesheetDayStore store;
  private AttendanceRuleService rules;
  private TimesheetVersionStore versions;
  private TimesheetSummaryReader reader;

  @BeforeEach
  void setUp() {
    timesheets = mock(TimesheetRepository.class);
    store = mock(TimesheetDayStore.class);
    rules = mock(AttendanceRuleService.class);
    versions = mock(TimesheetVersionStore.class);
    reader = new TimesheetSummaryReader(timesheets, store, rules, versions);
  }

  @Test
  void readsClosedTimesheetFromClosedVersionSnapshotIgnoringLaterRuleChanges() {
    Timesheet sheet = new Timesheet(GROUP_ID, COMPANY_ID, MONTH);
    sheet.close(Instant.now(), "HR");
    when(timesheets.findByCompanyIdAndMonth(COMPANY_ID, MONTH.atDay(1)))
        .thenReturn(Optional.of(sheet));

    TimesheetTotalsDto totals =
        new TimesheetTotalsDto(
            new BigDecimal("22"),
            new BigDecimal("20"),
            new BigDecimal("21"),
            BigDecimal.ZERO,
            Map.of(AbsenceKind.ANNUAL.name(), new BigDecimal("1")),
            0,
            List.of(0, 1, 0, 1),
            16,
            0,
            0,
            0,
            new BigDecimal("5"),
            new BigDecimal("9.5"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            false);
    List<TimesheetDayDto> days =
        List.of(
            day(LocalDate.of(2026, 6, 1), "X", BigDecimal.ONE, new BigDecimal("2")),
            day(LocalDate.of(2026, 6, 7), "NT", BigDecimal.ZERO, new BigDecimal("1.5")),
            day(LocalDate.of(2026, 6, 15), "LE_CU", BigDecimal.ZERO, new BigDecimal("1.5")));
    TimesheetResponse snapshot =
        new TimesheetResponse(
            COMPANY_ID,
            "2026-06",
            "CLOSED",
            Instant.now(),
            "HR",
            Instant.now(),
            "HR",
            1,
            List.of(5, 10, 15),
            List.of(new AttendanceSymbolDto(TimesheetRule.HOLIDAY, "LE_CU", "L")),
            List.of(
                new TimesheetRowResponse(
                    EMP_ID, "NV001", "Nguyễn A", UUID.randomUUID(), "IT", days, totals)));
    when(versions.get(sheet.getId(), 1))
        .thenReturn(
            Optional.of(
                new vn.hrmpig.attendance.internal.dto.TimesheetVersionResponse(
                    1, Instant.now(), "HR", null, null, null, null, snapshot)));

    EmployeeTimesheetSummary summary = reader.read(COMPANY_ID, EMP_ID, MONTH).orElseThrow();

    verifyNoInteractions(rules);
    assertThat(summary.timesheetStatus()).isEqualTo("CLOSED");
    assertThat(summary.standardUnits()).isEqualByComparingTo("22");
    assertThat(summary.workUnits()).isEqualByComparingTo("20");
    assertThat(summary.paidUnits()).isEqualByComparingTo("21");
    assertThat(summary.annualLeaveUnits()).isEqualByComparingTo("1");
    assertThat(summary.overtimeWeekdayHours()).isEqualByComparingTo("2");
    assertThat(summary.overtimeWeeklyOffHours()).isEqualByComparingTo("1.5");
    assertThat(summary.overtimeHolidayHours()).isEqualByComparingTo("1.5");
  }

  @Test
  void readsDraftTimesheetSafelyWhenRuleHasFewerLateBucketsOrChangedHolidaySymbol() {
    Timesheet sheet = new Timesheet(GROUP_ID, COMPANY_ID, MONTH);
    when(timesheets.findByCompanyIdAndMonth(COMPANY_ID, MONTH.atDay(1)))
        .thenReturn(Optional.of(sheet));

    DayResult lateDay =
        new DayResult(
            "X",
            BigDecimal.ONE,
            BigDecimal.ONE,
            Map.of(),
            BigDecimal.ZERO,
            20,
            0,
            0,
            3,
            false,
            Set.of(),
            BigDecimal.ZERO);
    DayResult holidayDay =
        new DayResult(
            "LE_CU",
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            Map.of(),
            BigDecimal.ZERO,
            0,
            0,
            0,
            -1,
            false,
            Set.of(),
            BigDecimal.ONE);
    when(store.days(sheet.getId(), EMP_ID))
        .thenReturn(
            List.of(
                new StoredDay(
                    UUID.randomUUID(),
                    EMP_ID,
                    LocalDate.of(2026, 6, 1),
                    lateDay,
                    new BigDecimal("2"),
                    null,
                    false,
                    BigDecimal.ZERO),
                new StoredDay(
                    UUID.randomUUID(),
                    EMP_ID,
                    LocalDate.of(2026, 6, 2),
                    holidayDay,
                    new BigDecimal("3"),
                    null,
                    false,
                    BigDecimal.ZERO)));
    TimesheetRule changedRule =
        new TimesheetRule(
            List.of(10),
            0,
            null,
            3,
            new OvertimeRates(150, 200, 300),
            StandardDays.SHIFT_CALENDAR,
            Map.of(TimesheetRule.HOLIDAY, "LE_MOI"));
    when(rules.ruleOf(COMPANY_ID)).thenReturn(changedRule);

    EmployeeTimesheetSummary summary = reader.read(COMPANY_ID, EMP_ID, MONTH).orElseThrow();

    assertThat(summary.timesheetStatus()).isEqualTo("DRAFT");
    assertThat(summary.overtimeWeekdayHours()).isEqualByComparingTo("2");
    assertThat(summary.overtimeHolidayHours()).isEqualByComparingTo("3");
  }

  @Test
  void readsClosedMonthSummariesInOneSnapshotAndReturnsEmptyForDraft() {
    Timesheet draft = new Timesheet(GROUP_ID, COMPANY_ID, MONTH);
    when(timesheets.findByCompanyIdAndMonth(COMPANY_ID, MONTH.atDay(1)))
        .thenReturn(Optional.of(draft));
    assertThat(reader.readClosedMonth(COMPANY_ID, MONTH, 22)).isEmpty();

    Timesheet closed = new Timesheet(GROUP_ID, COMPANY_ID, MONTH);
    closed.close(Instant.now(), "HR");
    when(timesheets.findByCompanyIdAndMonth(COMPANY_ID, MONTH.atDay(1)))
        .thenReturn(Optional.of(closed));
    TimesheetTotalsDto totals =
        new TimesheetTotalsDto(
            new BigDecimal("22"),
            new BigDecimal("21"),
            new BigDecimal("22"),
            BigDecimal.ZERO,
            Map.of(AbsenceKind.ANNUAL.name(), BigDecimal.ONE),
            0,
            List.of(0, 0),
            0,
            0,
            0,
            0,
            new BigDecimal("4"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            false);
    TimesheetResponse snapshot =
        new TimesheetResponse(
            COMPANY_ID,
            "2026-06",
            "CLOSED",
            Instant.now(),
            "HR",
            Instant.now(),
            "HR",
            1,
            List.of(5),
            List.of(),
            List.of(
                new TimesheetRowResponse(
                    EMP_ID,
                    "NV001",
                    "Nguyễn A",
                    UUID.randomUUID(),
                    "IT",
                    List.of(
                        day(LocalDate.of(2026, 6, 1), "X", BigDecimal.ONE, new BigDecimal("4"))),
                    totals)));
    when(versions.get(closed.getId(), 1))
        .thenReturn(
            Optional.of(
                new vn.hrmpig.attendance.internal.dto.TimesheetVersionResponse(
                    1, Instant.now(), "HR", null, null, null, null, snapshot)));

    vn.hrmpig.attendance.ClosedMonthTimesheet result =
        reader.readClosedMonth(COMPANY_ID, MONTH, 22).orElseThrow();

    assertThat(result.versionNumber()).isEqualTo(1);
    assertThat(result.standardWorkdays()).isEqualTo(22);
    assertThat(result.byEmployeeId()).containsKey(EMP_ID);
    assertThat(result.byEmployeeId().get(EMP_ID).overtimeWeekdayHours()).isEqualByComparingTo("4");
  }

  @Test
  void readsClosedMonthHeaderWithoutLoadingSnapshotJson() {
    Timesheet draft = new Timesheet(GROUP_ID, COMPANY_ID, MONTH);
    when(timesheets.findByCompanyIdAndMonth(COMPANY_ID, MONTH.atDay(1)))
        .thenReturn(Optional.of(draft));
    assertThat(reader.readClosedHeader(COMPANY_ID, MONTH)).isEmpty();

    Timesheet closed = new Timesheet(GROUP_ID, COMPANY_ID, MONTH);
    closed.close(Instant.now(), "HR");
    when(timesheets.findByCompanyIdAndMonth(COMPANY_ID, MONTH.atDay(1)))
        .thenReturn(Optional.of(closed));

    vn.hrmpig.attendance.ClosedMonthHeader header =
        reader.readClosedHeader(COMPANY_ID, MONTH).orElseThrow();
    assertThat(header.versionNumber()).isEqualTo(1);
    assertThat(header.closedAt()).isNotNull();
    verifyNoInteractions(versions);
  }

  private static TimesheetDayDto day(
      LocalDate date, String symbol, BigDecimal standardUnits, BigDecimal overtimeHours) {
    return new TimesheetDayDto(
        date,
        symbol,
        standardUnits,
        BigDecimal.ZERO,
        0,
        0,
        0,
        overtimeHours,
        false,
        List.of(),
        null,
        false,
        BigDecimal.ZERO);
  }
}
