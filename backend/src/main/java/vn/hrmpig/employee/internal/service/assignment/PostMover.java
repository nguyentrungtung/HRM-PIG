package vn.hrmpig.employee.internal.service.assignment;

import java.util.Set;
import org.springframework.stereotype.Component;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.internal.entity.Assignment;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.entity.EmployeeField;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;

/** Copies a started main post onto the employee record and logs the changed fields (BR-20). */
@Component
class PostMover {

  static final String EMPLOYEE_ENTITY = "EMPLOYEE";

  private final EmployeeRepository employees;
  private final AuditFacade audit;

  PostMover(EmployeeRepository employees, AuditFacade audit) {
    this.employees = employees;
    this.audit = audit;
  }

  /**
   * Moves {@code employee} to the post of {@code row}.
   *
   * @return whether anything changed
   */
  boolean move(Employee employee, Assignment row, AuditEntry.Actor actor) {
    Set<EmployeeField> fields = employee.moveTo(row.post());
    if (fields.isEmpty()) {
      return false;
    }
    employees.saveAndFlush(employee);
    audit.record(
        new AuditEntry(
            employee.getCompanyId(),
            actor,
            AuditAction.UPDATE,
            EMPLOYEE_ENTITY,
            employee.getId(),
            fields.stream().sorted().map(Enum::name).toList()));
    return true;
  }
}
