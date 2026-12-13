package vn.hrmpig.employee.internal.service.contract;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import vn.hrmpig.employee.ContractStatus;
import vn.hrmpig.employee.ContractType;

/** BR-06 for labour contracts: dates by type, no overlap, status from the dates. */
public final class ContractRules {

  /** Days before the end date when a contract is "expiring" and HR is reminded (BR-06). */
  public static final int NOTICE_DAYS = 30;

  private ContractRules() {}

  /**
   * Contracts with a term end after they start; indefinite ones have no end.
   *
   * @param type contract kind
   * @param start first day
   * @param end last day, or null
   * @return whether the dates fit the kind
   */
  public static boolean datesValid(ContractType type, LocalDate start, LocalDate end) {
    if (type == null || start == null) {
      return true;
    }
    return type.hasTerm() ? end != null && end.isAfter(start) : end == null;
  }

  /**
   * The last day a contract is in force: the earlier of its end and its termination date.
   *
   * @param end end date, or null
   * @param terminatedOn termination date, or null
   * @return last day, or null when it runs without end
   */
  public static LocalDate lastDay(LocalDate end, LocalDate terminatedOn) {
    if (end == null) {
      return terminatedOn;
    }
    return terminatedOn != null && terminatedOn.isBefore(end) ? terminatedOn : end;
  }

  /**
   * Whether two periods share a day; a null last day runs forever.
   *
   * @param firstStart first day of the first period
   * @param firstLast last day of the first period, or null
   * @param secondStart first day of the second period
   * @param secondLast last day of the second period, or null
   * @return true when they overlap
   */
  public static boolean overlaps(
      LocalDate firstStart, LocalDate firstLast, LocalDate secondStart, LocalDate secondLast) {
    boolean firstEndsEarlier = firstLast != null && firstLast.isBefore(secondStart);
    boolean secondEndsEarlier = secondLast != null && secondLast.isBefore(firstStart);
    return !firstEndsEarlier && !secondEndsEarlier;
  }

  /**
   * Status on {@code today}.
   *
   * @param end end date, or null
   * @param terminatedOn termination date, or null
   * @param today the day of reading
   * @return the status
   */
  public static ContractStatus status(LocalDate end, LocalDate terminatedOn, LocalDate today) {
    if (terminatedOn != null) {
      return ContractStatus.TERMINATED;
    }
    if (end == null) {
      return ContractStatus.ACTIVE;
    }
    if (today.isAfter(end)) {
      return ContractStatus.EXPIRED;
    }
    return ChronoUnit.DAYS.between(today, end) <= NOTICE_DAYS
        ? ContractStatus.EXPIRING
        : ContractStatus.ACTIVE;
  }
}
