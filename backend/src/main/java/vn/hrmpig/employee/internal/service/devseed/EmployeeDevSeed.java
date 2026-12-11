package vn.hrmpig.employee.internal.service.devseed;

import jakarta.validation.Validator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.internal.service.EmployeeService;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;
import vn.hrmpig.shared.devseed.DevSeedValidation;

/**
 * Demo employee records (TASK-050): twenty per demo company, spread over its units, created through
 * {@link EmployeeService} so codes, encryption and the audit log work as for real records. The
 * first four of each company carry the e-mails of the demo accounts and so get linked to them
 * (AC2). The staff of the demo manager's unit have him as direct manager (TASK-026).
 */
@Component
@DevSeedOnly
class EmployeeDevSeed implements DevSeedStep {

  /** Same people on every run. */
  static final long PEOPLE_SEED = 42L;

  private static final int PER_COMPANY = 20;
  private static final List<String> ACCOUNT_TITLES =
      List.of("Giám đốc chi nhánh", "Chuyên viên nhân sự", "Trưởng phòng", "Nhân viên văn phòng");
  private static final List<String> TITLES =
      List.of(
          "Nhân viên kinh doanh",
          "Kế toán viên",
          "Kỹ sư chăn nuôi",
          "Bác sĩ thú y",
          "Kỹ thuật viên",
          "Nhân viên kho",
          "Công nhân sản xuất");

  private final EmployeeService employees;
  private final Validator validator;

  EmployeeDevSeed(EmployeeService employees, Validator validator) {
    this.employees = employees;
    this.validator = validator;
  }

  @Override
  public int order() {
    return 30;
  }

  @Override
  public void seed(DevSeedContext context) {
    DemoPeople people = new DemoPeople(PEOPLE_SEED);
    for (String company : context.companyCodes()) {
      for (int i = 0; i < PER_COMPANY; i++) {
        create(context, company, i, people);
      }
    }
  }

  /** The i-th person of a company: the first four hold the demo accounts. */
  private void create(DevSeedContext context, String company, int i, DemoPeople people) {
    boolean accountHolder = i < DevSeedContext.ACCOUNT_PREFIXES.size();
    String prefix = accountHolder ? DevSeedContext.ACCOUNT_PREFIXES.get(i) : null;
    List<String> units = context.unitCodes(company);
    UUID managed = context.managedUnit(company);
    boolean inManaged =
        DevSeedContext.MANAGER_PREFIX.equals(prefix)
            || DevSeedContext.STAFF_PREFIX.equals(prefix);
    UUID unitId =
        inManaged
            ? managed // the manager and demo staff work in the unit he leads
            : context.unit(company, units.get(i % units.size()));
    String email =
        accountHolder
            ? DevSeedContext.accountEmail(prefix, company)
            : "%s.nv%02d@hrm.local".formatted(company.toLowerCase(Locale.ROOT), i + 1);
    String title = accountHolder ? ACCOUNT_TITLES.get(i) : TITLES.get(i % TITLES.size());
    UUID managerId =
        !DevSeedContext.MANAGER_PREFIX.equals(prefix)
                && !"admin".equals(prefix)
                && !"hr".equals(prefix)
                && unitId.equals(managed)
            ? context.accountHolder(company, DevSeedContext.MANAGER_PREFIX)
            : null;
    UUID id =
        employees
            .create(
                DevSeedValidation.valid(
                    validator,
                    people.next(context.company(company), unitId, email, title, managerId)))
            .id();
    if (accountHolder) {
      context.putAccountHolder(company, prefix, id);
    }
  }
}
