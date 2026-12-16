package vn.hrmpig.attendance.internal.service.timesheet;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.hrmpig.workflow.WorkdayCalendarPort.Half;
import vn.hrmpig.workflow.WorkflowFacade.ApprovedRequest;

/** TASK-036 AC14, AC15, AC24: approved requests become absences by half and excuses. */
class RequestCoverageTest {

  private static final LocalDate TUE = LocalDate.of(2026, 11, 10);
  private static final LocalDate WED = TUE.plusDays(1);
  private static final LocalDate THU = TUE.plusDays(2);

  @Test
  void leaveFromTuesdayAfternoonToThursdayMorningCoversHalves() {
    List<ApprovedRequest> leave =
        List.of(request("ANNUAL_LEAVE", TUE, THU, Half.AFTERNOON, Half.MORNING, null));

    assertThat(RequestCoverage.on(TUE.minusDays(1), leave).absences()).isEmpty();
    assertThat(RequestCoverage.on(TUE, leave).absences())
        .containsExactly(new DayAbsence(AbsenceKind.ANNUAL, false, true));
    assertThat(RequestCoverage.on(WED, leave).absences())
        .containsExactly(new DayAbsence(AbsenceKind.ANNUAL, true, true));
    assertThat(RequestCoverage.on(THU, leave).absences())
        .containsExactly(new DayAbsence(AbsenceKind.ANNUAL, true, false));
  }

  @Test
  void eachTypeAndStatutoryKindHasItsAbsence() {
    // AC14 and Q17
    assertThat(kind("BUSINESS_TRIP", null)).isEqualTo(AbsenceKind.BUSINESS_TRIP);
    assertThat(kind("UNPAID_LEAVE", null)).isEqualTo(AbsenceKind.UNPAID);
    assertThat(kind("STATUTORY_LEAVE", "Ốm đau")).isEqualTo(AbsenceKind.SICK);
    assertThat(kind("STATUTORY_LEAVE", "Con ốm")).isEqualTo(AbsenceKind.CHILD_SICK);
    assertThat(kind("STATUTORY_LEAVE", "Thai sản")).isEqualTo(AbsenceKind.MATERNITY);
    assertThat(kind("STATUTORY_LEAVE", "Khám thai")).isEqualTo(AbsenceKind.PRENATAL);
    assertThat(kind("STATUTORY_LEAVE", "Dưỡng sức")).isEqualTo(AbsenceKind.RECOVERY);
    assertThat(kind("STATUTORY_LEAVE", "Kết hôn")).isEqualTo(AbsenceKind.MARRIAGE);
    assertThat(kind("STATUTORY_LEAVE", "Con kết hôn")).isEqualTo(AbsenceKind.CHILD_MARRIAGE);
    assertThat(kind("STATUTORY_LEAVE", "Tang")).isEqualTo(AbsenceKind.FUNERAL);
    assertThat(kind("STATUTORY_LEAVE", "Hiếu hỷ")).isEqualTo(AbsenceKind.PERSONAL_PAID);
  }

  @Test
  void lateEarlyAndExplanationRequestsExcuse() {
    // AC15
    List<ApprovedRequest> requests =
        List.of(
            request("LATE_EARLY", TUE, TUE, null, null, "Đi muộn"),
            request("LATE_EARLY", WED, WED, null, null, "Về sớm"),
            request("ATTENDANCE_EXPLANATION", THU, THU, null, null, null));

    assertThat(RequestCoverage.on(TUE, requests).excuses()).containsExactly(DayInput.Excuse.LATE);
    assertThat(RequestCoverage.on(WED, requests).excuses()).containsExactly(DayInput.Excuse.EARLY);
    assertThat(RequestCoverage.on(THU, requests).excuses()).containsExactly(DayInput.Excuse.DAY);
    assertThat(RequestCoverage.on(THU, requests).absences()).isEmpty();
  }

  @Test
  void approvedOvertimeHoursAddUpOnTheDay() {
    List<ApprovedRequest> requests =
        List.of(
            request("OVERTIME", TUE, TUE, null, null, null, new BigDecimal("2")),
            request("OVERTIME", TUE, TUE, null, null, null, new BigDecimal("1.5")));

    assertThat(RequestCoverage.on(TUE, requests).overtimeHours()).isEqualByComparingTo("3.5");
    assertThat(RequestCoverage.on(WED, requests).overtimeHours()).isEqualByComparingTo("0");
  }

  private static AbsenceKind kind(String template, String kind) {
    return RequestCoverage.on(TUE, List.of(request(template, TUE, TUE, null, null, kind)))
        .absences()
        .getFirst()
        .kind();
  }

  private static ApprovedRequest request(
      String template, LocalDate from, LocalDate to, Half fromHalf, Half toHalf, String kind) {
    return request(template, from, to, fromHalf, toHalf, kind, null);
  }

  @SuppressWarnings("checkstyle:ParameterNumber")
  private static ApprovedRequest request(
      String template,
      LocalDate from,
      LocalDate to,
      Half fromHalf,
      Half toHalf,
      String kind,
      BigDecimal hours) {
    return new ApprovedRequest(
        UUID.randomUUID(), UUID.randomUUID(), template, from, to, fromHalf, toHalf, kind, hours);
  }
}
