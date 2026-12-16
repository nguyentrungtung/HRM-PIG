package vn.hrmpig.payroll.internal.service;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.payroll.internal.dto.PayrollEmployeeOption;

/** Lists active employees visible to a payroll viewer for formula dry-run selection. */
@Service
public class PayrollEmployeeLookupService {

  private static final int MAX_RESULTS = 20;

  private final PayrollGuard guard;
  private final EmployeeFacade employees;

  PayrollEmployeeLookupService(PayrollGuard guard, EmployeeFacade employees) {
    this.guard = guard;
    this.employees = employees;
  }

  /** Returns up to 20 active employees in the caller's scope matching {@code query}. */
  @Transactional(readOnly = true)
  public List<PayrollEmployeeOption> search(UUID companyId, String query) {
    CallerAccess caller = guard.require(companyId, Action.VIEW);
    String term = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
    return employees.activeEmployees(companyId).stream()
        .filter(e -> caller.reaches(companyId, e.unitId(), e.accountId()))
        .filter(e -> term.isEmpty() || matches(e, term))
        .sorted(
            Comparator.comparing(EmployeeSummary::code, Comparator.nullsLast(String::compareTo)))
        .limit(MAX_RESULTS)
        .map(e -> new PayrollEmployeeOption(e.id(), e.code(), e.fullName()))
        .toList();
  }

  private static boolean matches(EmployeeSummary employee, String term) {
    String code = employee.code() == null ? "" : employee.code().toLowerCase(Locale.ROOT);
    String name = employee.fullName() == null ? "" : employee.fullName().toLowerCase(Locale.ROOT);
    return code.contains(term) || name.contains(term);
  }
}
