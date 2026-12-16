package vn.hrmpig.leave.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.leave.LeaveAccrualPausePort;
import vn.hrmpig.leave.internal.dto.LeaveAdjustmentRequest;
import vn.hrmpig.leave.internal.dto.LeaveAdjustmentResponse;
import vn.hrmpig.leave.internal.dto.LeaveBalanceResponse;
import vn.hrmpig.leave.internal.entity.LeaveAdjustment;
import vn.hrmpig.leave.internal.entity.LeaveBalanceRecord;
import vn.hrmpig.leave.internal.repository.LeaveAdjustmentRepository;
import vn.hrmpig.leave.internal.repository.LeaveBalanceRecordRepository;
import vn.hrmpig.leave.internal.service.LeaveCalculator.Accrual;
import vn.hrmpig.leave.internal.service.LeaveCalculator.BalanceSnapshot;
import vn.hrmpig.leave.internal.service.LeaveCalculator.DeductionSplit;
import vn.hrmpig.leave.internal.service.LeaveCalculator.PolicySpec;
import vn.hrmpig.leave.internal.service.LeaveCalculator.StoredLedger;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.PageResponse;

/** Computes, lists, adjusts and deducts annual-leave balances (US-18, BR-13, BR-21). */
@Service
public class LeaveBalanceService {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final LeavePolicyService policies;
  private final LeaveBalanceRecordRepository balances;
  private final LeaveAdjustmentRepository adjustments;
  private final EmployeeFacade employees;
  private final LeaveGuard guard;
  private final Clock clock;
  private final LeaveAccrualPausePort pauses;

  /** Wires repositories, employee facade, guard, clock and the accrual pauses. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public LeaveBalanceService(
      LeavePolicyService policies,
      LeaveBalanceRecordRepository balances,
      LeaveAdjustmentRepository adjustments,
      EmployeeFacade employees,
      LeaveGuard guard,
      Clock clock,
      LeaveAccrualPausePort pauses) {
    this.pauses = pauses;
    this.policies = policies;
    this.balances = balances;
    this.adjustments = adjustments;
    this.employees = employees;
    this.guard = guard;
    this.clock = clock;
  }

  /** Lists leave balances visible to the caller's {@code DataScope} in {@code companyId}. */
  @Transactional(readOnly = true)
  public PageResponse<LeaveBalanceResponse> list(
      UUID companyId, Integer yearParam, String q, int page, int size) {
    CallerAccess access = guard.checkView(companyId);
    policies.checkCompanyVisible(companyId);
    LocalDate today = today();
    int year = yearParam != null ? yearParam : today.getYear();
    String needle = q == null ? "" : q.strip().toLowerCase(Locale.ROOT);

    List<EmployeeSummary> scoped =
        employees.activeEmployees(companyId).stream()
            .filter(emp -> access.reaches(companyId, emp.unitId(), emp.accountId()))
            .filter(emp -> matchesSearch(emp, needle))
            .toList();

    int clampedSize = Math.clamp(size, 1, PageResponse.MAX_SIZE);
    int clampedPage = Math.max(0, page);
    int total = scoped.size();
    int totalPages = total == 0 ? 0 : (total + clampedSize - 1) / clampedSize;
    int from = Math.min(clampedPage * clampedSize, total);
    int to = Math.min(from + clampedSize, total);

    PolicySpec policy = policies.specFor(companyId);
    Map<UUID, LeaveBalanceRecord> stored =
        balances.findByCompanyIdAndYear(companyId, year).stream()
            .collect(Collectors.toMap(LeaveBalanceRecord::getEmployeeId, Function.identity()));

    List<LeaveBalanceResponse> rows =
        scoped.subList(from, to).stream()
            .map(emp ->
                toResponse(
                    emp,
                    year,
                    today,
                    policy,
                    toLedger(stored.get(emp.id())),
                    accrual(companyId, emp, year)))
            .toList();
    return new PageResponse<>(rows, clampedPage, clampedSize, total, totalPages);
  }

  /** Lists manual adjustments of an employee in a year (filtered by {@code DataScope}). */
  @Transactional(readOnly = true)
  public List<LeaveAdjustmentResponse> listAdjustments(
      UUID companyId, UUID employeeId, Integer yearParam) {
    CallerAccess access = guard.checkView(companyId);
    final EmployeeSummary emp = requireEmployeeInCompany(companyId, employeeId);
    if (!access.reaches(companyId, emp.unitId(), emp.accountId())) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Employee not in scope");
    }
    int year = yearParam != null ? yearParam : today().getYear();
    return adjustments
        .findByCompanyIdAndEmployeeIdAndYearOrderByCreatedAtDesc(companyId, employeeId, year)
        .stream()
        .map(adj ->
            new LeaveAdjustmentResponse(
                adj.getId(),
                adj.getEmployeeId(),
                adj.getYear(),
                adj.getDeltaDays(),
                adj.getReason(),
                adj.getCreatedBy(),
                adj.getCreatedAt()))
        .toList();
  }

  /** Records a manual adjustment with mandatory reason (US-18 AC6). */
  @Transactional
  public LeaveBalanceResponse adjust(
      UUID companyId, UUID employeeId, LeaveAdjustmentRequest request) {
    guard.checkManage(companyId);
    policies.checkCompanyVisible(companyId);
    if (request.deltaDays().signum() == 0
        || !LeaveCalculator.isHalfDayMultiple(request.deltaDays())) {
      throw new BusinessException(LeaveErrorCode.INVALID_HALF_DAY_STEP);
    }
    final EmployeeSummary emp = requireEmployeeInCompany(companyId, employeeId);
    UUID groupId = policies.groupId();
    LeaveBalanceRecord record = lockOrCreate(groupId, companyId, employeeId, request.year());
    record.addAdjustment(request.deltaDays());
    balances.saveAndFlush(record);
    adjustments.saveAndFlush(
        new LeaveAdjustment(
            groupId,
            companyId,
            employeeId,
            request.year(),
            request.deltaDays(),
            request.reason().strip()));
    PolicySpec policy = policies.specFor(companyId);
    return toResponse(
        emp,
        request.year(),
        today(),
        policy,
        toLedger(record),
        accrual(companyId, emp, request.year()));
  }

  /**
   * Remaining leave days for {@link vn.hrmpig.workflow.LeaveBalancePort} and {@code LeaveFacade}.
   */
  @Transactional(readOnly = true)
  public BigDecimal remaining(UUID companyId, UUID employeeId, int year) {
    LocalDate today = today();
    Optional<EmployeeSummary> employee =
        employees.summary(employeeId).filter(emp -> emp.companyId().equals(companyId));
    LocalDate hireDate =
        employee.map(EmployeeSummary::hireDate).orElse(LocalDate.of(year - 1, 1, 1));
    Accrual accrual = employee.map(emp -> accrual(companyId, emp, year)).orElse(Accrual.NONE);
    PolicySpec policy = policies.specFor(companyId);
    StoredLedger ledger =
        balances
            .findByEmployeeIdAndYear(employeeId, year)
            .map(LeaveBalanceService::toLedger)
            .orElse(StoredLedger.ZERO);
    return LeaveCalculator.compute(policy, hireDate, year, today, ledger, accrual).remaining();
  }

  /**
   * Deducts approved annual leave, consuming unexpired carry-over first (TASK-032 Q2).
   *
   * @return the days taken from carry-over
   */
  @Transactional
  public BigDecimal deduct(
      UUID groupId, UUID companyId, UUID employeeId, int year, BigDecimal days) {
    PolicySpec policy = policies.specFor(companyId);
    LeaveBalanceRecord record = lockOrCreate(groupId, companyId, employeeId, year);
    DeductionSplit split =
        LeaveCalculator.splitDeduction(policy, year, today(), toLedger(record), days);
    record.recordDeduction(split.fromCarryOver(), split.fromCurrentYear());
    balances.saveAndFlush(record);
    return split.fromCarryOver();
  }

  /**
   * Gives back the days of a revoked approved leave or a reopened month (TASK-036 AC18, AC36),
   * reversing the deduction's split when {@code fromCarryOver} is known.
   */
  @Transactional
  public void refund(
      UUID groupId,
      UUID companyId,
      UUID employeeId,
      int year,
      BigDecimal days,
      BigDecimal fromCarryOver) {
    LeaveBalanceRecord record = lockOrCreate(groupId, companyId, employeeId, year);
    record.recordRefund(days, fromCarryOver);
    balances.saveAndFlush(record);
  }

  private LeaveBalanceRecord lockOrCreate(UUID groupId, UUID companyId, UUID employeeId, int year) {
    balances.acquireLedgerLock("lv_balance:" + employeeId + ":" + year);
    return balances
        .findForUpdateByEmployeeIdAndYear(employeeId, year)
        .orElseGet(() ->
            balances.saveAndFlush(new LeaveBalanceRecord(groupId, companyId, employeeId, year)));
  }

  private EmployeeSummary requireEmployeeInCompany(UUID companyId, UUID employeeId) {
    return employees
        .summary(employeeId)
        .filter(emp -> emp.companyId().equals(companyId) && emp.working())
        .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "Employee not found"));
  }

  private LocalDate today() {
    return LocalDate.now(clock.withZone(VN_ZONE));
  }

  private static boolean matchesSearch(EmployeeSummary emp, String needle) {
    if (needle.isEmpty()) {
      return true;
    }
    return emp.fullName().toLowerCase(Locale.ROOT).contains(needle)
        || emp.code().toLowerCase(Locale.ROOT).contains(needle);
  }

  private static StoredLedger toLedger(LeaveBalanceRecord record) {
    if (record == null) {
      return StoredLedger.ZERO;
    }
    return new StoredLedger(
        record.getCarriedOver(),
        record.getCarriedOverUsed(),
        record.getAdjusted(),
        record.getUsed());
  }

  private Accrual accrual(UUID companyId, EmployeeSummary emp, int year) {
    return new Accrual(emp.leavingOn(), pauses.pausedMonths(companyId, emp.id(), year));
  }

  private static LeaveBalanceResponse toResponse(
      EmployeeSummary emp,
      int year,
      LocalDate today,
      PolicySpec policy,
      StoredLedger ledger,
      Accrual accrual) {
    BalanceSnapshot snap =
        LeaveCalculator.compute(policy, emp.hireDate(), year, today, ledger, accrual);
    return new LeaveBalanceResponse(
        emp.id(),
        emp.code(),
        emp.fullName(),
        emp.unitId(),
        emp.hireDate(),
        year,
        snap.annualQuota(),
        snap.entitled(),
        snap.carriedOver(),
        snap.adjusted(),
        snap.used(),
        snap.remaining());
  }
}
