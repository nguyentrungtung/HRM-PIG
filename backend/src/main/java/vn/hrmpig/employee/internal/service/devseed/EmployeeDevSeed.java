package vn.hrmpig.employee.internal.service.devseed;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.internal.service.EmployeeService;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedStep;

/**
 * Demo employee records (TASK-050): twenty per demo company, spread over its units, created through
 * {@link EmployeeService} so codes, encryption and the audit log work as for real records. The
 * first four of each company carry the e-mails of the demo accounts and so get linked to them
 * (AC2).
 */
@Component
@ConditionalOnProperty(name = "app.seed.demo", havingValue = "true")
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

  EmployeeDevSeed(EmployeeService employees) {
    this.employees = employees;
  }

  @Override
  public int order() {
    return 30;
  }

  @Override
  public void seed(DevSeedContext context) {
    DemoPeople people = new DemoPeople(PEOPLE_SEED);
    for (String company : context.companyCodes()) {
      UUID companyId = context.company(company);
      List<String> units = context.unitCodes(company);
      for (int i = 0; i < PER_COMPANY; i++) {
        UUID unitId = context.unit(company, units.get(i % units.size()));
        boolean accountHolder = i < DevSeedContext.ACCOUNT_PREFIXES.size();
        String email =
            accountHolder
                ? DevSeedContext.accountEmail(DevSeedContext.ACCOUNT_PREFIXES.get(i), company)
                : "%s.nv%02d@hrm.local".formatted(company.toLowerCase(Locale.ROOT), i + 1);
        String title = accountHolder ? ACCOUNT_TITLES.get(i) : TITLES.get(i % TITLES.size());
        employees.create(people.next(companyId, unitId, email, title));
      }
    }
  }
}
