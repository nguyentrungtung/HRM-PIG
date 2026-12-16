package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import vn.hrmpig.workflow.WorkdayCalendarPort.Half;
import vn.hrmpig.workflow.WorkflowFacade.ApprovedRequest;

/**
 * What the approved requests of one employee mean on one day (TASK-036 AC14, AC15, AC24): absences
 * by half, the lateness, early leave or whole day they forgive, and the overtime hours approved.
 */
public final class RequestCoverage {

  private static final String LATE = "Đi muộn";
  private static final String EARLY = "Về sớm";

  /** Statutory leave kinds (Q17) by the value the request carries. */
  private static final Map<String, AbsenceKind> STATUTORY =
      Map.of(
          "Ốm đau", AbsenceKind.SICK,
          "Con ốm", AbsenceKind.CHILD_SICK,
          "Thai sản", AbsenceKind.MATERNITY,
          "Khám thai", AbsenceKind.PRENATAL,
          "Dưỡng sức", AbsenceKind.RECOVERY,
          "Kết hôn", AbsenceKind.MARRIAGE,
          "Con kết hôn", AbsenceKind.CHILD_MARRIAGE,
          "Tang", AbsenceKind.FUNERAL);

  /**
   * The requests' effect on a day.
   *
   * @param absences approved absences covering the day, by half
   * @param excuses what the day's explanation or late/early requests forgive
   * @param overtimeHours overtime hours approved for the day
   */
  public record Cover(
      List<DayAbsence> absences, Set<DayInput.Excuse> excuses, BigDecimal overtimeHours) {}

  private RequestCoverage() {}

  /** The effect of {@code requests} (one employee's) on {@code date}. */
  public static Cover on(LocalDate date, List<ApprovedRequest> requests) {
    List<DayAbsence> absences = new ArrayList<>();
    Set<DayInput.Excuse> excuses = EnumSet.noneOf(DayInput.Excuse.class);
    BigDecimal overtime = BigDecimal.ZERO;
    for (ApprovedRequest request : requests) {
      if (date.isBefore(request.from()) || date.isAfter(request.to())) {
        continue;
      }
      switch (request.templateCode()) {
        case "LATE_EARLY" -> excuses.addAll(lateOrEarly(request.kind()));
        case "ATTENDANCE_EXPLANATION" -> excuses.add(DayInput.Excuse.DAY);
        case "OVERTIME" ->
            overtime = overtime.add(request.hours() == null ? BigDecimal.ZERO : request.hours());
        default -> absences.add(absence(date, request));
      }
    }
    return new Cover(List.copyOf(absences), Set.copyOf(excuses), overtime);
  }

  /** "Đi muộn" forgives lateness, "Về sớm" early leave; without a kind, both. */
  private static Set<DayInput.Excuse> lateOrEarly(String kind) {
    if (EARLY.equals(kind)) {
      return Set.of(DayInput.Excuse.EARLY);
    }
    return LATE.equals(kind)
        ? Set.of(DayInput.Excuse.LATE)
        : Set.of(DayInput.Excuse.LATE, DayInput.Excuse.EARLY);
  }

  /** The halves of {@code date} the request covers: its first day may start in the afternoon. */
  private static DayAbsence absence(LocalDate date, ApprovedRequest request) {
    boolean morning = !(date.equals(request.from()) && request.fromHalf() == Half.AFTERNOON);
    boolean afternoon = !(date.equals(request.to()) && request.toHalf() == Half.MORNING);
    return new DayAbsence(kindOf(request), morning, afternoon);
  }

  private static AbsenceKind kindOf(ApprovedRequest request) {
    return switch (request.templateCode()) {
      case "ANNUAL_LEAVE" -> AbsenceKind.ANNUAL;
      case "UNPAID_LEAVE" -> AbsenceKind.UNPAID;
      case "BUSINESS_TRIP" -> AbsenceKind.BUSINESS_TRIP;
      default ->
          STATUTORY.getOrDefault(
              request.kind() == null ? "" : request.kind().strip(), AbsenceKind.PERSONAL_PAID);
    };
  }
}
