package vn.hrmpig.payroll.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.identity.DataScope.CompanyReach;
import vn.hrmpig.payroll.internal.dto.PayrollEmployeeOption;

class PayrollEmployeeLookupServiceTest {

  private static final UUID COMPANY_ID = UUID.randomUUID();
  private static final UUID UNIT_A = UUID.randomUUID();
  private static final UUID UNIT_B = UUID.randomUUID();

  @Test
  void filtersByCallerScopeSearchTermAndCapsAtTwenty() {
    PayrollGuard guard = mock(PayrollGuard.class);
    EmployeeFacade employees = mock(EmployeeFacade.class);

    CallerAccess unitViewer =
        new CallerAccess(
            UUID.randomUUID(),
            "payroll@example.com",
            false,
            Map.of(COMPANY_ID, Set.of("PAYROLL:VIEW")),
            new DataScope(
                false, Map.of(COMPANY_ID, new CompanyReach(false, Set.of(UNIT_A), false))));
    when(guard.require(COMPANY_ID, Action.VIEW)).thenReturn(unitViewer);

    List<EmployeeSummary> pool =
        new java.util.ArrayList<>(
            IntStream.rangeClosed(1, 25)
                .mapToObj(
                    i -> emp(UNIT_A, String.format("EMP-%03d", 26 - i), "Nhân viên " + (26 - i)))
                .toList());
    pool.add(emp(UNIT_B, "EMP-999", "Ngoài phạm vi"));
    when(employees.activeEmployees(COMPANY_ID)).thenReturn(pool);

    PayrollEmployeeLookupService service = new PayrollEmployeeLookupService(guard, employees);
    List<PayrollEmployeeOption> allVisible = service.search(COMPANY_ID, null);
    assertThat(allVisible).hasSize(20);
    assertThat(allVisible.getFirst().code()).isEqualTo("EMP-001");
    assertThat(allVisible).noneMatch(e -> "EMP-999".equals(e.code()));

    List<PayrollEmployeeOption> filtered = service.search(COMPANY_ID, "emp-025");
    assertThat(filtered).extracting(PayrollEmployeeOption::code).containsExactly("EMP-025");

    List<PayrollEmployeeOption> blocked = service.search(COMPANY_ID, "Ngoài phạm vi");
    assertThat(blocked).isEmpty();
  }

  private static EmployeeSummary emp(UUID unitId, String code, String fullName) {
    return new EmployeeSummary(
        UUID.randomUUID(),
        COMPANY_ID,
        unitId,
        code,
        fullName,
        LocalDate.of(2025, 1, 1),
        null,
        true,
        null);
  }
}
