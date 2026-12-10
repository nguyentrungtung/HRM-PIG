package vn.hrmpig.employee.internal.service;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.entity.EmployeeField;
import vn.hrmpig.identity.CallerAccess;

/** Writes the audit lines of employee records (BR-20): field names only, never values. */
@Component
class EmployeeAuditor {

  static final String ENTITY_TYPE = "EMPLOYEE";

  private final AuditFacade audit;
  private final EmployeeGuard guard;

  EmployeeAuditor(AuditFacade audit, EmployeeGuard guard) {
    this.audit = audit;
    this.guard = guard;
  }

  /** Logs {@code action} on {@code employee}, unless nothing changed. */
  void record(AuditAction action, Employee employee, Collection<EmployeeField> fields) {
    if (action == AuditAction.UPDATE && fields.isEmpty()) {
      return;
    }
    CallerAccess caller = guard.caller();
    audit.record(
        new AuditEntry(
            employee.getCompanyId(),
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            action,
            ENTITY_TYPE,
            employee.getId(),
            fields.stream().sorted().map(Enum::name).toList()));
  }

  /** Logs the sensitive fields shown in full, when there are any (Q3: every opening counts). */
  void viewed(Employee employee) {
    Set<EmployeeField> shown = EnumSet.noneOf(EmployeeField.class);
    add(shown, EmployeeField.NATIONAL_ID, employee.getNationalId());
    add(shown, EmployeeField.TAX_CODE, employee.getTaxCode());
    add(shown, EmployeeField.SOCIAL_INSURANCE_NO, employee.getSocialInsuranceNo());
    add(shown, EmployeeField.BANK_ACCOUNT, employee.getBankAccount());
    if (employee.getDependents().stream().anyMatch(d -> d.getTaxCode() != null)) {
      shown.add(EmployeeField.DEPENDENT_TAX_CODE);
    }
    record(AuditAction.VIEW_SENSITIVE, employee, List.copyOf(shown));
  }

  private static void add(Set<EmployeeField> shown, EmployeeField field, String value) {
    if (value != null) {
      shown.add(field);
    }
  }
}
