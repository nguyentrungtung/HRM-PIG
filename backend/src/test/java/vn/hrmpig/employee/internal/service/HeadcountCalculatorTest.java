package vn.hrmpig.employee.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.hrmpig.employee.ContractType;
import vn.hrmpig.employee.internal.dto.HeadcountRows.AssignmentRow;
import vn.hrmpig.employee.internal.dto.HeadcountRows.ContractRow;
import vn.hrmpig.employee.internal.dto.HeadcountRows.EmployeeRow;

/**
 * Pure unit tests for monthly headcount, turnover, contract breakdown and unit resolution (US-23).
 */
class HeadcountCalculatorTest {

  private static final LocalDate START = LocalDate.of(2027, 3, 1);
  private static final LocalDate END = LocalDate.of(2027, 3, 31);
  private static final LocalDate AS_OF = LocalDate.of(2027, 3, 31);

  @Test
  void computesOpeningJoinedLeftAndClosingAcrossMonthBoundaries() {
    UUID unitA = UUID.randomUUID();
    UUID unitB = UUID.randomUUID();

    // 1. Stayer hired before March, transferred to unitB in April -> stays in unitA for March
    UUID emp1 = UUID.randomUUID();
    // 2. Hired on March 1 (first day), leaves in April -> joined=1, closing=1, fixed-term expiring
    // in 15 days
    UUID emp2 = UUID.randomUUID();
    // 3. Hired before March, leaves on March 1 -> opening=1, left=1, closing=0
    UUID emp3 = UUID.randomUUID();
    // 4. Hired March 5, leaves March 31 -> joined=1, left=1, closing=0
    UUID emp4 = UUID.randomUUID();
    // 5. Hired before March, left Feb 28 -> excluded completely
    UUID emp5 = UUID.randomUUID();
    // 6. Hired March 20, active, NO contract on March 31 -> joined=1, closing=1, noContract=1
    UUID emp6 = UUID.randomUUID();

    List<EmployeeRow> people =
        List.of(
            new EmployeeRow(emp1, unitB, LocalDate.of(2026, 5, 10), null),
            new EmployeeRow(emp2, unitA, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 4, 15)),
            new EmployeeRow(emp3, unitA, LocalDate.of(2026, 1, 5), LocalDate.of(2027, 3, 1)),
            new EmployeeRow(emp4, unitB, LocalDate.of(2027, 3, 5), LocalDate.of(2027, 3, 31)),
            new EmployeeRow(emp5, unitA, LocalDate.of(2026, 1, 1), LocalDate.of(2027, 2, 28)),
            new EmployeeRow(emp6, unitA, LocalDate.of(2027, 3, 20), null));

    List<AssignmentRow> primaries =
        List.of(
            new AssignmentRow(emp1, unitA, LocalDate.of(2026, 5, 10), LocalDate.of(2027, 3, 31)),
            new AssignmentRow(emp1, unitB, LocalDate.of(2027, 4, 1), null));

    List<ContractRow> contracts =
        List.of(
            new ContractRow(emp1, ContractType.INDEFINITE, LocalDate.of(2026, 5, 10), null, null),
            new ContractRow(
                emp2,
                ContractType.FIXED_TERM,
                LocalDate.of(2027, 3, 1),
                LocalDate.of(2027, 4, 15),
                null),
            // emp6 has only an expired contract before March 31
            new ContractRow(
                emp6,
                ContractType.PROBATION,
                LocalDate.of(2027, 1, 1),
                LocalDate.of(2027, 2, 28),
                null));

    HeadcountCalculator.CompanyResult company =
        HeadcountCalculator.computeCompany(people, primaries, contracts, START, END, AS_OF);

    assertThat(company.opening()).isEqualTo(2); // emp1, emp3
    assertThat(company.joined()).isEqualTo(3); // emp2, emp4, emp6
    assertThat(company.left()).isEqualTo(2); // emp3, emp4
    assertThat(company.closing()).isEqualTo(3); // emp1, emp2, emp6 -> 2 + 3 - 2 == 3
    assertThat(company.expiringContracts()).isEqualTo(1); // emp2 ends 2027-04-15 (<= 30 days)
    assertThat(company.indefiniteContracts()).isEqualTo(1); // emp1
    assertThat(company.fixedTermContracts()).isEqualTo(1); // emp2
    assertThat(company.probationContracts()).isZero();
    assertThat(company.noContractCount()).isEqualTo(1); // emp6
    // turnover = left / ((opening + closing) / 2) * 100 = 2 / 2.5 * 100 = 80.0
    assertThat(
            HeadcountCalculator.turnoverRatePct(
                company.opening(), company.left(), company.closing()))
        .isEqualTo(80.0);

    var byUnit =
        HeadcountCalculator.computeUnits(
            List.of(unitA, unitB),
            people,
            primaries,
            contracts,
            new HeadcountCalculator.Period(START, END, AS_OF));
    // emp1 was in unitA at end of March despite April transfer to unitB
    assertThat(byUnit.get(unitA).closing()).isEqualTo(3);
    assertThat(byUnit.get(unitA).opening()).isEqualTo(2);
    assertThat(byUnit.get(unitA).joined()).isEqualTo(2);
    assertThat(byUnit.get(unitA).left()).isEqualTo(1);
    assertThat(byUnit.get(unitA).noContractCount()).isEqualTo(1);

    assertThat(byUnit.get(unitB).opening()).isZero();
    assertThat(byUnit.get(unitB).joined()).isEqualTo(1); // emp4
    assertThat(byUnit.get(unitB).left()).isEqualTo(1); // emp4
    assertThat(byUnit.get(unitB).closing()).isZero();
  }

  @Test
  void zeroDenominatorTurnoverReturnsZero() {
    assertThat(HeadcountCalculator.turnoverRatePct(0, 0, 0)).isEqualTo(0.0);
  }
}
