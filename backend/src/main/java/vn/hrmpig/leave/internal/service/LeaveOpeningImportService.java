package vn.hrmpig.leave.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.leave.internal.entity.LeaveAdjustment;
import vn.hrmpig.leave.internal.entity.LeaveBalanceRecord;
import vn.hrmpig.leave.internal.repository.LeaveAdjustmentRepository;
import vn.hrmpig.leave.internal.repository.LeaveBalanceRecordRepository;
import vn.hrmpig.shared.excel.ExcelImports;
import vn.hrmpig.shared.excel.ExcelRow;
import vn.hrmpig.shared.excel.ExcelSheets;
import vn.hrmpig.shared.excel.RowError;

/**
 * Opening leave balances from Excel (TASK-036 AC5): each row adds an adjustment "Số dư đầu kỳ" to
 * the employee's yearly ledger, on top of what the policy accrues. One bad row and nothing is
 * written; an employee gets at most one opening balance per year.
 */
@Service
public class LeaveOpeningImportService {

  /** Reason of the adjustments this import writes. */
  public static final String REASON = "Số dư đầu kỳ";

  static final String CODE = "Mã nhân viên";
  static final String YEAR = "Năm";
  static final String DAYS = "Số dư đầu kỳ";
  static final String NOTE = "Ghi chú";

  private static final int FIRST_YEAR = 2000;
  private static final BigDecimal MAX_DAYS = BigDecimal.valueOf(366);
  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private static final List<String[]> COLUMNS =
      List.of(
          new String[] {CODE, "Có", "Mã hồ sơ của nhân viên đang làm việc, ví dụ NV00012"},
          new String[] {YEAR, "Có", "Năm của quỹ phép, ví dụ 2026"},
          new String[] {
            DAYS,
            "Có",
            "Số ngày phép còn lại mang sang, từ 0, bước 0,5; cộng thêm vào phép hệ thống tính"
          },
          new String[] {NOTE, "Không", "Không lưu, chỉ để người lập file ghi nhớ"});

  private final LeavePolicyService policies;
  private final LeaveBalanceRecordRepository balances;
  private final LeaveAdjustmentRepository adjustments;
  private final EmployeeFacade employees;
  private final LeaveGuard guard;
  private final Clock clock;

  LeaveOpeningImportService(
      LeavePolicyService policies,
      LeaveBalanceRecordRepository balances,
      LeaveAdjustmentRepository adjustments,
      EmployeeFacade employees,
      LeaveGuard guard,
      Clock clock) {
    this.policies = policies;
    this.balances = balances;
    this.adjustments = adjustments;
    this.employees = employees;
    this.guard = guard;
    this.clock = clock;
  }

  /** The template: the columns and a guide sheet. */
  public static byte[] template() {
    return ExcelSheets.template("Quỹ phép đầu kỳ", COLUMNS);
  }

  /**
   * Writes every row of {@code rows}; 422 {@code COMMON_IMPORT_ROWS_INVALID} with every refused row
   * when any is refused.
   *
   * @return how many balances were written
   */
  @Transactional
  public int importRows(UUID companyId, List<ExcelRow> rows) {
    CallerAccess caller = guard.checkManage(companyId);
    policies.checkCompanyVisible(companyId);
    Map<String, EmployeeSummary> byCode =
        employees.activeEmployees(companyId).stream()
            .filter(e -> caller.reaches(companyId, e.unitId(), e.accountId()))
            .collect(Collectors.toMap(e -> key(e.code()), Function.identity(), (a, b) -> a));
    Set<String> done = new HashSet<>();
    adjustments
        .findByCompanyIdAndReason(companyId, REASON)
        .forEach(a -> done.add(a.getEmployeeId() + "/" + a.getYear()));
    int lastYear = LocalDate.now(clock.withZone(VN_ZONE)).getYear() + 1;
    List<RowError> errors = new ArrayList<>();
    List<Parsed> parsed = new ArrayList<>();
    Map<String, Integer> seen = new HashMap<>();
    for (ExcelRow row : rows) {
      Parsed p = parse(row, byCode, lastYear, errors);
      if (p == null) {
        continue;
      }
      String slot = p.employee().id() + "/" + p.year();
      Integer first = seen.putIfAbsent(slot, row.number());
      if (done.contains(slot)) {
        errors.add(
            new RowError(row.number(), CODE, "Nhân viên đã có số dư đầu kỳ năm " + p.year()));
      } else if (first != null) {
        errors.add(new RowError(row.number(), CODE, "Trùng nhân viên và năm với dòng " + first));
      } else {
        parsed.add(p);
      }
    }
    if (!errors.isEmpty()) {
      errors.sort(Comparator.comparingInt(RowError::row));
      throw ExcelImports.rowsInvalid(rows.size(), errors);
    }
    UUID groupId = policies.groupId();
    int totalRows = rows.size();
    parsed.sort(
        Comparator.comparing((Parsed p) -> p.employee().id()).thenComparingInt(Parsed::year));
    parsed.forEach(p -> write(groupId, companyId, p, totalRows));
    return parsed.size();
  }

  private static Parsed parse(
      ExcelRow row, Map<String, EmployeeSummary> byCode, int lastYear, List<RowError> errors) {
    final int before = errors.size();
    String code = row.get(CODE);
    EmployeeSummary employee = code == null ? null : byCode.get(key(code));
    if (employee == null) {
      errors.add(
          new RowError(
              row.number(),
              CODE,
              code == null
                  ? "Bắt buộc"
                  : "Không có nhân viên đang làm việc mã " + code + " trong phạm vi của bạn"));
    }
    BigDecimal year = ExcelImports.number(row.get(YEAR));
    boolean yearOk =
        year != null
            && year.stripTrailingZeros().scale() <= 0
            && year.compareTo(BigDecimal.valueOf(FIRST_YEAR)) >= 0
            && year.compareTo(BigDecimal.valueOf(lastYear)) <= 0;
    if (!yearOk) {
      errors.add(new RowError(row.number(), YEAR, "Năm từ " + FIRST_YEAR + " đến " + lastYear));
    }
    BigDecimal days = ExcelImports.number(row.get(DAYS));
    boolean daysOk =
        days != null
            && days.signum() >= 0
            && days.compareTo(MAX_DAYS) <= 0
            && LeaveCalculator.isHalfDayMultiple(days);
    if (!daysOk) {
      errors.add(new RowError(row.number(), DAYS, "Số ngày từ 0 đến 366, bước 0,5"));
    }
    return errors.size() == before
        ? new Parsed(row.number(), employee, year.intValue(), days)
        : null;
  }

  private void write(UUID groupId, UUID companyId, Parsed p, int totalRows) {
    UUID employeeId = p.employee().id();
    balances.acquireLedgerLock("lv_balance:" + employeeId + ":" + p.year());
    LeaveBalanceRecord record =
        balances
            .findForUpdateByEmployeeIdAndYear(employeeId, p.year())
            .orElseGet(() ->
                balances.saveAndFlush(
                    new LeaveBalanceRecord(groupId, companyId, employeeId, p.year())));
    if (p.days().signum() == 0) {
      return; // the ledger exists; an adjustment of 0 days says nothing
    }
    record.addAdjustment(p.days());
    balances.saveAndFlush(record);
    try {
      adjustments.saveAndFlush(
          new LeaveAdjustment(groupId, companyId, employeeId, p.year(), p.days(), REASON));
    } catch (DataIntegrityViolationException ex) {
      throw ExcelImports.rowsInvalid(
          totalRows,
          List.of(
              new RowError(p.rowNumber(), CODE, "Nhân viên đã có số dư đầu kỳ năm " + p.year())));
    }
  }

  private static String key(String text) {
    return text.strip().toLowerCase(Locale.ROOT);
  }

  private record Parsed(int rowNumber, EmployeeSummary employee, int year, BigDecimal days) {}
}
