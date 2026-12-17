package vn.hrmpig.payroll.internal.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.payroll.internal.entity.EmployeeSalary;
import vn.hrmpig.payroll.internal.entity.SalaryValues;
import vn.hrmpig.payroll.internal.repository.EmployeeSalaryRepository;
import vn.hrmpig.shared.excel.ExcelImports;
import vn.hrmpig.shared.excel.ExcelRow;
import vn.hrmpig.shared.excel.ExcelSheets;
import vn.hrmpig.shared.excel.RowError;

/**
 * Opening employee salary profiles from Excel (US-53, BR-44, AC4, AC6). Validates all rows before
 * writing (all-or-nothing) and upserts idempotently on {@code (company_id, employee_id,
 * effective_from)}.
 */
@Service
public class SalaryOpeningImportService {

  static final String CODE = "Mã nhân viên";
  static final String EFFECTIVE_FROM = "Ngày hiệu lực";
  static final String BASE_SALARY = "Lương cơ bản";
  static final String INSURANCE_SALARY = "Lương đóng bảo hiểm";
  static final String TAXABLE_ALLOWANCE = "Phụ cấp chịu thuế";
  static final String NON_TAXABLE_ALLOWANCE = "Phụ cấp không chịu thuế";
  static final String DEPENDENTS = "Số người phụ thuộc";
  static final String BANK_ACCOUNT = "Số tài khoản";
  static final String BANK_NAME = "Ngân hàng";
  static final String BANK_BRANCH = "Chi nhánh";
  static final String ALLOWANCE_DETAIL = "Chi tiết phụ cấp";
  static final String NOTE = "Ghi chú";

  static final List<String> REQUIRED_COLUMNS =
      List.of(CODE, EFFECTIVE_FROM, BASE_SALARY, INSURANCE_SALARY);

  private static final long MAX_VND = 999_999_999_999L;
  private static final int MAX_DEPENDENTS = 50;

  private static final List<String[]> COLUMNS =
      List.of(
          new String[] {CODE, "Có", "Mã hồ sơ nhân viên đang làm việc, ví dụ NV00001"},
          new String[] {EFFECTIVE_FROM, "Có", "Ngày áp dụng dạng dd/mm/yyyy, ví dụ 01/01/2026"},
          new String[] {BASE_SALARY, "Có", "Lương cơ bản VND nguyên không âm (0..999999999999)"},
          new String[] {
            INSURANCE_SALARY, "Có", "Lương đóng BHXH VND nguyên không âm (0..999999999999)"
          },
          new String[] {
            TAXABLE_ALLOWANCE, "Không", "Phụ cấp chịu thuế VND nguyên >= 0 (mặc định 0)"
          },
          new String[] {
            NON_TAXABLE_ALLOWANCE, "Không", "Phụ cấp không chịu thuế VND nguyên >= 0 (mặc định 0)"
          },
          new String[] {DEPENDENTS, "Không", "Số người phụ thuộc nguyên 0..50 (mặc định 0)"},
          new String[] {BANK_ACCOUNT, "Không", "Số tài khoản nhận lương (tối đa 50 ký tự)"},
          new String[] {BANK_NAME, "Không", "Tên ngân hàng (tối đa 120 ký tự)"},
          new String[] {BANK_BRANCH, "Không", "Chi nhánh ngân hàng (tối đa 120 ký tự)"},
          new String[] {
            ALLOWANCE_DETAIL, "Không", "Mô tả chi tiết khoản phụ cấp (tối đa 500 ký tự)"
          },
          new String[] {NOTE, "Không", "Ghi chú (tối đa 500 ký tự)"});

  private final EmployeeSalaryRepository repository;
  private final EmployeeFacade employees;
  private final OrganizationFacade organization;
  private final PayrollGuard guard;
  private final AuditFacade audit;

  SalaryOpeningImportService(
      EmployeeSalaryRepository repository,
      EmployeeFacade employees,
      OrganizationFacade organization,
      PayrollGuard guard,
      AuditFacade audit) {
    this.repository = repository;
    this.employees = employees;
    this.organization = organization;
    this.guard = guard;
    this.audit = audit;
  }

  /** Builds the .xlsx template with header row and Vietnamese guide sheet. */
  public static byte[] template() {
    return ExcelSheets.template("Thông tin lương đầu kỳ", COLUMNS);
  }

  /** Verifies caller permissions before decompressing or parsing an uploaded workbook. */
  public void checkImportAccess(UUID companyId) {
    guard.requireSensitive(companyId, Action.CREATE);
  }

  /**
   * Validates every row and idempotently upserts all salary milestones; throws 422 {@code
   * COMMON_IMPORT_ROWS_INVALID} without writing any row if any row fails validation.
   */
  @Transactional
  public int importRows(UUID companyId, List<ExcelRow> rows) {
    CallerAccess caller = guard.requireSensitive(companyId, Action.CREATE);
    if (rows.isEmpty()) {
      return 0;
    }
    Map<String, EmployeeSummary> byCode =
        employees.activeEmployees(companyId).stream()
            .filter(e -> caller.reaches(companyId, e.unitId(), e.accountId()))
            .collect(Collectors.toMap(e -> key(e.code()), Function.identity(), (a, b) -> a));

    List<RowError> errors = new ArrayList<>();
    List<Parsed> parsed = parseAll(rows, byCode, errors);
    if (!errors.isEmpty()) {
      errors.sort(Comparator.comparingInt(RowError::row));
      throw ExcelImports.rowsInvalid(rows.size(), errors);
    }

    organization.lockCompany(companyId);
    UUID groupId = organization.groupId();
    Set<UUID> employeeIds = parsed.stream().map(p -> p.employee().id()).collect(Collectors.toSet());
    Map<String, EmployeeSalary> existingBySlot =
        repository.findByCompanyIdAndEmployeeIdIn(companyId, employeeIds).stream()
            .collect(
                Collectors.toMap(
                    e -> slotKey(e.getEmployeeId(), e.getEffectiveFrom()),
                    Function.identity(),
                    (a, b) -> a));
    parsed.sort(
        Comparator.comparing((Parsed p) -> p.employee().id())
            .thenComparing(p -> p.values().effectiveFrom()));
    for (Parsed p : parsed) {
      upsert(groupId, companyId, caller, p, existingBySlot);
    }
    repository.flush();
    return parsed.size();
  }

  private static List<Parsed> parseAll(
      List<ExcelRow> rows, Map<String, EmployeeSummary> byCode, List<RowError> errors) {
    List<Parsed> parsed = new ArrayList<>();
    Map<String, Integer> seen = new HashMap<>();
    for (ExcelRow row : rows) {
      Parsed item = parseRow(row, byCode, errors);
      if (item == null) {
        continue;
      }
      String slot = item.employee().id() + "/" + item.values().effectiveFrom();
      Integer first = seen.putIfAbsent(slot, row.number());
      if (first != null) {
        errors.add(
            new RowError(
                row.number(),
                EFFECTIVE_FROM,
                "Trùng nhân viên và ngày hiệu lực với dòng " + first));
      } else {
        parsed.add(item);
      }
    }
    return parsed;
  }

  private static Parsed parseRow(
      ExcelRow row, Map<String, EmployeeSummary> byCode, List<RowError> errors) {
    final int before = errors.size();
    EmployeeSummary emp = resolveEmployee(row, byCode, errors);
    LocalDate effectiveFrom = resolveDate(row, errors);
    Long base = parseVnd(row, BASE_SALARY, true, errors);
    Long insurance = parseVnd(row, INSURANCE_SALARY, true, errors);
    Long taxable = parseVnd(row, TAXABLE_ALLOWANCE, false, errors);
    Long nonTaxable = parseVnd(row, NON_TAXABLE_ALLOWANCE, false, errors);
    Integer dependents = parseDependents(row, errors);
    String bankAccount = parseText(row, BANK_ACCOUNT, 50, errors);
    String bankName = parseText(row, BANK_NAME, 120, errors);
    String bankBranch = parseText(row, BANK_BRANCH, 120, errors);
    String allowanceDetail = parseText(row, ALLOWANCE_DETAIL, 500, errors);
    String note = parseText(row, NOTE, 500, errors);
    if (errors.size() > before) {
      return null;
    }
    return new Parsed(
        emp,
        new SalaryValues(
            effectiveFrom,
            base,
            insurance,
            taxable,
            nonTaxable,
            allowanceDetail,
            dependents,
            bankAccount,
            bankName,
            bankBranch,
            note));
  }

  private static EmployeeSummary resolveEmployee(
      ExcelRow row, Map<String, EmployeeSummary> byCode, List<RowError> errors) {
    String code = row.get(CODE);
    EmployeeSummary emp = code == null ? null : byCode.get(key(code));
    if (emp == null) {
      errors.add(
          new RowError(
              row.number(),
              CODE,
              code == null
                  ? "Bắt buộc"
                  : "Không có nhân viên đang làm việc mã " + code + " trong phạm vi của bạn"));
    }
    return emp;
  }

  private static LocalDate resolveDate(ExcelRow row, List<RowError> errors) {
    String raw = row.get(EFFECTIVE_FROM);
    LocalDate date = ExcelImports.date(raw);
    if (date == null) {
      errors.add(
          new RowError(
              row.number(),
              EFFECTIVE_FROM,
              raw == null ? "Bắt buộc" : "Ngày không hợp lệ (cần dạng dd/mm/yyyy)"));
    }
    return date;
  }

  private static Long parseVnd(
      ExcelRow row, String column, boolean required, List<RowError> errors) {
    String raw = row.get(column);
    if (raw == null) {
      if (required) {
        errors.add(new RowError(row.number(), column, "Bắt buộc"));
      }
      return 0L;
    }
    Long value = ExcelImports.wholeLong(raw, MAX_VND);
    if (value == null) {
      errors.add(new RowError(row.number(), column, "Cần số nguyên VND từ 0 đến " + MAX_VND));
      return 0L;
    }
    return value;
  }

  private static Integer parseDependents(ExcelRow row, List<RowError> errors) {
    String raw = row.get(DEPENDENTS);
    if (raw == null) {
      return 0;
    }
    Long value = ExcelImports.wholeLong(raw, MAX_DEPENDENTS);
    if (value == null) {
      errors.add(new RowError(row.number(), DEPENDENTS, "Cần số nguyên từ 0 đến 50"));
      return 0;
    }
    return value.intValue();
  }

  private static String parseText(ExcelRow row, String column, int maxLen, List<RowError> errors) {
    String raw = row.get(column);
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String clean = raw.strip();
    if (clean.length() > maxLen) {
      errors.add(new RowError(row.number(), column, "Tối đa " + maxLen + " ký tự"));
    }
    return clean;
  }

  private void upsert(
      UUID groupId,
      UUID companyId,
      CallerAccess caller,
      Parsed p,
      Map<String, EmployeeSalary> existingBySlot) {
    UUID employeeId = p.employee().id();
    EmployeeSalary entity = existingBySlot.get(slotKey(employeeId, p.values().effectiveFrom()));
    if (entity != null) {
      List<String> changed = entity.apply(p.values());
      EmployeeSalary saved = repository.save(entity);
      List<String> auditFields = new ArrayList<>();
      auditFields.add("IMPORT");
      auditFields.addAll(changed);
      audit.record(
          new AuditEntry(
              companyId,
              new AuditEntry.Actor(caller.accountId(), caller.email()),
              AuditAction.UPDATE,
              EmployeeSalaryService.ENTITY_TYPE,
              saved.getId(),
              auditFields));
      return;
    }
    EmployeeSalary created =
        repository.save(new EmployeeSalary(groupId, companyId, employeeId, p.values()));
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            AuditAction.CREATE,
            EmployeeSalaryService.ENTITY_TYPE,
            created.getId(),
            List.of("IMPORT")));
  }

  private static String slotKey(UUID employeeId, LocalDate effectiveFrom) {
    return employeeId + "/" + effectiveFrom;
  }

  private static String key(String text) {
    return text.strip().toLowerCase(Locale.ROOT);
  }

  private record Parsed(EmployeeSummary employee, SalaryValues values) {}
}
