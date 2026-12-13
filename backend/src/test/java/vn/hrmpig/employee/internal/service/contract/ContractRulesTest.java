package vn.hrmpig.employee.internal.service.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import vn.hrmpig.employee.ContractStatus;
import vn.hrmpig.employee.ContractType;

/** BR-06 (TASK-021 TC-10, TC-11): dates, overlap and status of labour contracts. */
class ContractRulesTest {

  private static final LocalDate JAN_1 = LocalDate.of(2026, 1, 1);
  private static final LocalDate JUN_30 = LocalDate.of(2026, 6, 30);

  @Test
  void followsBr06() {
    // contracts with a term need an end after the start; indefinite ones have no end
    assertThat(ContractRules.datesValid(ContractType.FIXED_TERM, JAN_1, null)).isFalse();
    assertThat(ContractRules.datesValid(ContractType.PROBATION, JAN_1, null)).isFalse();
    assertThat(ContractRules.datesValid(ContractType.FIXED_TERM, JAN_1, JAN_1)).isFalse();
    assertThat(ContractRules.datesValid(ContractType.FIXED_TERM, JAN_1, JUN_30)).isTrue();
    assertThat(ContractRules.datesValid(ContractType.INDEFINITE, JAN_1, null)).isTrue();
    assertThat(ContractRules.datesValid(ContractType.INDEFINITE, JAN_1, JUN_30)).isFalse();

    // overlap: an open end runs forever; touching days overlap, the next day does not
    LocalDate jun15 = LocalDate.of(2026, 6, 15);
    LocalDate jul1 = LocalDate.of(2026, 7, 1);
    assertThat(ContractRules.overlaps(JAN_1, JUN_30, jun15, null)).isTrue();
    assertThat(ContractRules.overlaps(JAN_1, JUN_30, JUN_30, null)).isTrue();
    assertThat(ContractRules.overlaps(JAN_1, JUN_30, jul1, null)).isFalse();
    assertThat(ContractRules.overlaps(jul1, null, JAN_1, JUN_30)).isFalse();
    assertThat(ContractRules.overlaps(JAN_1, null, jul1, LocalDate.of(2026, 12, 31))).isTrue();

    // a terminated contract ends on its termination day
    LocalDate mar31 = LocalDate.of(2026, 3, 31);
    assertThat(ContractRules.lastDay(JUN_30, mar31)).isEqualTo(mar31);
    assertThat(ContractRules.lastDay(null, mar31)).isEqualTo(mar31);
    assertThat(ContractRules.lastDay(JUN_30, null)).isEqualTo(JUN_30);
    assertThat(ContractRules.lastDay(null, null)).isNull();
  }

  @Test
  void statusFollowsDates() {
    assertThat(ContractRules.status(JUN_30, null, LocalDate.of(2026, 5, 30)))
        .isEqualTo(ContractStatus.ACTIVE);
    assertThat(ContractRules.status(JUN_30, null, LocalDate.of(2026, 5, 31)))
        .isEqualTo(ContractStatus.EXPIRING);
    assertThat(ContractRules.status(JUN_30, null, JUN_30)).isEqualTo(ContractStatus.EXPIRING);
    assertThat(ContractRules.status(JUN_30, null, LocalDate.of(2026, 7, 1)))
        .isEqualTo(ContractStatus.EXPIRED);
    assertThat(ContractRules.status(null, null, LocalDate.of(2040, 1, 1)))
        .isEqualTo(ContractStatus.ACTIVE);
    assertThat(ContractRules.status(JUN_30, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 2, 1)))
        .isEqualTo(ContractStatus.TERMINATED);
  }
}
