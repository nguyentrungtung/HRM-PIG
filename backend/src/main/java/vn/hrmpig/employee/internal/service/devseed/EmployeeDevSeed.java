package vn.hrmpig.employee.internal.service.devseed;

import jakarta.validation.Validator;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.ContractType;
import vn.hrmpig.employee.internal.dto.ContractRequest;
import vn.hrmpig.employee.internal.service.EmployeeService;
import vn.hrmpig.employee.internal.service.contract.ContractService;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;
import vn.hrmpig.shared.devseed.DevSeedValidation;

/**
 * Demo employee records (TASK-050): twenty per demo company, spread over its units, created through
 * {@link EmployeeService} so codes, encryption and the audit log work as for real records. The
 * first four of each company carry the e-mails of the demo accounts and so get linked to them
 * (AC2). The staff of the demo manager's unit have him as direct manager (TASK-026). Each person
 * gets one labour contract (TASK-021); every fifth one ends within 30 days, so the expiry list and
 * the "Sắp hết hạn" label have data.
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

  private static final int EXPIRING_EVERY = 5;
  private static final int EXPIRING_IN_DAYS = 20;

  private final EmployeeService employees;
  private final ContractService contracts;
  private final Validator validator;
  private final Clock clock;

  EmployeeDevSeed(
      EmployeeService employees, ContractService contracts, Validator validator, Clock clock) {
    this.employees = employees;
    this.contracts = contracts;
    this.validator = validator;
    this.clock = clock;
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
    UUID unitId = resolveUnit(context, company, i, prefix);
    String email =
        accountHolder
            ? DevSeedContext.accountEmail(prefix, company)
            : "%s.nv%02d@hrm.local".formatted(company.toLowerCase(Locale.ROOT), i + 1);
    String title = accountHolder ? ACCOUNT_TITLES.get(i) : TITLES.get(i % TITLES.size());
    UUID managerId = resolveManager(context, company, prefix, unitId);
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
    contracts.add(id, contract(company, i));
  }

  /** Every fifth contract ends soon; the others run for a year or without end. */
  private ContractRequest contract(String company, int i) {
    LocalDate today = LocalDate.now(clock);
    String number = "HD-%s-%03d".formatted(company, i + 1);
    if (i % EXPIRING_EVERY == EXPIRING_EVERY - 1) {
      LocalDate end = today.plusDays(EXPIRING_IN_DAYS);
      return new ContractRequest(
          number, ContractType.FIXED_TERM, end.minusYears(1), end, null, null, null);
    }
    if (i % 2 == 0) {
      return new ContractRequest(
          number, ContractType.INDEFINITE, today.minusYears(2), null, null, null, null);
    }
    LocalDate start = today.minusMonths(3);
    return new ContractRequest(
        number, ContractType.FIXED_TERM, start, start.plusYears(1), null, null, null);
  }

  private static UUID resolveUnit(DevSeedContext context, String company, int i, String prefix) {
    if (DevSeedContext.MANAGER_PREFIX.equals(prefix)
        || DevSeedContext.STAFF_PREFIX.equals(prefix)) {
      return context.managedUnit(company);
    }
    List<String> units = context.unitCodes(company);
    return context.unit(company, units.get(i % units.size()));
  }

  private static UUID resolveManager(
      DevSeedContext context, String company, String prefix, UUID unitId) {
    if (DevSeedContext.STAFF_PREFIX.equals(prefix)
        || (prefix == null && unitId.equals(context.managedUnit(company)))) {
      return context.accountHolder(company, DevSeedContext.MANAGER_PREFIX);
    }
    return null;
  }
}
