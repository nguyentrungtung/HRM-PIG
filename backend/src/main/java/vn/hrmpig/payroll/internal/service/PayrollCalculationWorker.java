package vn.hrmpig.payroll.internal.service;

import jakarta.annotation.PreDestroy;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.attendance.AttendanceFacade;
import vn.hrmpig.attendance.ClosedMonthTimesheet;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmploymentSpan;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.payroll.internal.entity.EmployeeSalary;
import vn.hrmpig.payroll.internal.entity.PayrollRun;
import vn.hrmpig.payroll.internal.entity.PayrollRun.RunTotals;
import vn.hrmpig.payroll.internal.entity.PayrollRunStatus;
import vn.hrmpig.payroll.internal.entity.Payslip;
import vn.hrmpig.payroll.internal.entity.Payslip.EmployeeRef;
import vn.hrmpig.payroll.internal.repository.EmployeeSalaryRepository;
import vn.hrmpig.payroll.internal.repository.PayrollRunRepository;
import vn.hrmpig.payroll.internal.repository.PayslipRepository;
import vn.hrmpig.payroll.internal.service.PayrollCalculationEngine.ComputedPayslip;
import vn.hrmpig.payroll.internal.service.PayrollCalculationEngine.EmployeeCalcInput;
import vn.hrmpig.payroll.internal.service.PayrollCalculationEngine.PreparedRun;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.redis.RedisStreamQueue;
import vn.hrmpig.shared.redis.RedisStreamQueue.StreamJob;
import vn.hrmpig.shared.redis.RedisStreamQueue.StreamJobHandler;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/**
 * Redis Streams consumer for {@code jobs:payroll} that calculates payslips in 500-employee batches
 * (ADR-0005, Q4 < 5 min, SOLUTION.md §7).
 */
@Component
class PayrollCalculationWorker {

  static final String STREAM_NAME = "payroll";
  static final String CONSUMER_GROUP = "hrm";
  static final int BATCH_SIZE = 500;

  private static final Logger LOG = LoggerFactory.getLogger(PayrollCalculationWorker.class);

  private final RedisStreamQueue streamQueue;
  private final PayrollRunRepository runs;
  private final PayslipRepository payslips;
  private final EmployeeSalaryRepository salaries;
  private final AttendanceFacade attendance;
  private final EmployeeFacade employees;
  private final OrganizationFacade organizations;
  private final PayrollConfigBuilder configBuilder;
  private final PayrollCalculationEngine engine;
  private final CurrentTenant tenant;
  private final TransactionTemplate tx;
  private volatile AutoCloseable subscription;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  PayrollCalculationWorker(
      RedisStreamQueue streamQueue,
      PayrollRunRepository runs,
      PayslipRepository payslips,
      EmployeeSalaryRepository salaries,
      AttendanceFacade attendance,
      EmployeeFacade employees,
      OrganizationFacade organizations,
      PayrollConfigBuilder configBuilder,
      PayrollCalculationEngine engine,
      CurrentTenant tenant,
      TransactionTemplate tx) {
    this.streamQueue = streamQueue;
    this.runs = runs;
    this.payslips = payslips;
    this.salaries = salaries;
    this.attendance = attendance;
    this.employees = employees;
    this.organizations = organizations;
    this.configBuilder = configBuilder;
    this.engine = engine;
    this.tenant = tenant;
    this.tx = tx;
  }

  @EventListener(ApplicationReadyEvent.class)
  void startConsuming() {
    subscription =
        streamQueue.subscribe(
            STREAM_NAME,
            CONSUMER_GROUP,
            new StreamJobHandler() {
              @Override
              public void handle(StreamJob job) {
                processJob(job);
              }

              @Override
              public void onDeadLetter(StreamJob job, String error) {
                markFailed(job, error);
              }
            });
  }

  @PreDestroy
  void stopConsuming() {
    AutoCloseable sub = subscription;
    if (sub != null) {
      try {
        sub.close();
      } catch (Exception ex) {
        LOG.warn("Failed closing payroll stream subscription", ex);
      }
    }
  }

  /**
   * Enqueues a calculation job onto {@code jobs:payroll} strictly after the current DB transaction
   * commits (LESSONS 2026-12-17: avoids reading uncommitted rows or Modulith pool deadlocks).
   */
  void enqueueAfterCommit(UUID groupId, UUID companyId, UUID runId, int generation) {
    Runnable dispatch = () -> enqueueNow(groupId, companyId, runId, generation);
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              dispatch.run();
            }
          });
    } else {
      dispatch.run();
    }
  }

  private void enqueueNow(UUID groupId, UUID companyId, UUID runId, int generation) {
    try {
      streamQueue.enqueue(
          STREAM_NAME,
          runId + ":" + generation,
          Map.of(
              "groupId", groupId.toString(),
              "companyId", companyId.toString(),
              "runId", runId.toString(),
              "generation", Integer.toString(generation)));
    } catch (RuntimeException ex) {
      LOG.error("Failed to enqueue jobs:payroll runId={} generation={}", runId, generation, ex);
    }
  }

  void processJob(StreamJob job) {
    JobTarget target = JobTarget.from(job.fields());
    TenantContext ctx = TenantContext.companies(target.groupId(), Set.of(target.companyId()));
    tenant.runAs(ctx, () -> runForTarget(target));
  }

  private void runForTarget(JobTarget target) {
    RunClaim claim = tx.execute(s -> claimRun(target));
    if (claim == null) {
      return;
    }
    long totalGross = 0L;
    long totalInsurance = 0L;
    long totalPit = 0L;
    long totalNet = 0L;
    for (int i = 0; i < claim.spans().size(); i += BATCH_SIZE) {
      int end = Math.min(i + BATCH_SIZE, claim.spans().size());
      List<EmploymentSpan> batch = claim.spans().subList(i, end);
      BatchOutcome outcome = tx.execute(s -> processBatch(target, claim, batch, end));
      if (outcome == null || !outcome.continued()) {
        return;
      }
      totalGross += outcome.gross();
      totalInsurance += outcome.insurance();
      totalPit += outcome.pit();
      totalNet += outcome.net();
    }
    RunTotals totals = new RunTotals(totalGross, totalInsurance, totalPit, totalNet);
    tx.executeWithoutResult(s -> finalizeRun(target, claim, totals));
  }

  private RunClaim claimRun(JobTarget target) {
    PayrollRun run = runs.lockByIdAndCompanyId(target.runId(), target.companyId()).orElse(null);
    if (run == null
        || run.getStatus() != PayrollRunStatus.DRAFT
        || run.getCalcGeneration() != target.generation()) {
      return null;
    }
    YearMonth month = run.getMonth();
    ClosedMonthTimesheet timesheet =
        attendance
            .closedMonthSummaries(target.companyId(), month)
            .orElseThrow(() ->
                new BusinessException(
                    PayrollErrorCode.TIMESHEET_NOT_CLOSED, "Timesheet is not closed for " + month));
    PreparedRun prepared = engine.prepare(configBuilder.readSnapshot(run.getConfigSnapshotJson()));
    List<EmploymentSpan> spans =
        employees.employedBetween(target.companyId(), month.atDay(1), month.atEndOfMonth());
    Set<UUID> unitIds =
        spans.stream().map(e -> e.unitOn(month.atEndOfMonth())).collect(Collectors.toSet());
    Map<UUID, String> unitNames = organizations.unitNames(unitIds);
    run.startCalculating(spans.size());
    runs.saveAndFlush(run);
    return new RunClaim(month, timesheet, prepared, spans, unitNames);
  }

  private BatchOutcome processBatch(
      JobTarget target, RunClaim claim, List<EmploymentSpan> batch, int processedSoFar) {
    PayrollRun run = runs.lockByIdAndCompanyId(target.runId(), target.companyId()).orElse(null);
    if (run == null
        || run.getStatus() != PayrollRunStatus.DRAFT
        || run.getCalcGeneration() != target.generation()) {
      return BatchOutcome.ABORTED;
    }
    List<UUID> empIds = batch.stream().map(EmploymentSpan::id).toList();
    LocalDate asOf = claim.month().atEndOfMonth();
    Map<UUID, EmployeeSalary> salaryByEmp = effectiveSalaries(target.companyId(), empIds, asOf);
    Map<UUID, Payslip> existingByEmp =
        payslips.findByPayRunIdAndEmployeeIdIn(target.runId(), empIds).stream()
            .collect(Collectors.toMap(Payslip::getEmployeeId, p -> p));

    List<Payslip> toSave = new ArrayList<>(batch.size());
    long batchGross = 0L;
    long batchInsurance = 0L;
    long batchPit = 0L;
    long batchNet = 0L;
    for (EmploymentSpan span : batch) {
      Payslip slip = computeRow(target, claim, span, salaryByEmp.get(span.id()), existingByEmp);
      toSave.add(slip);
      batchGross += slip.getGrossAmount();
      batchInsurance += slip.getInsuranceAmount();
      batchPit += slip.getPitAmount();
      batchNet += slip.getNetAmount();
    }
    payslips.saveAllAndFlush(toSave);
    run.recordProgress(processedSoFar);
    runs.saveAndFlush(run);
    return new BatchOutcome(true, batchGross, batchInsurance, batchPit, batchNet);
  }

  private Payslip computeRow(
      JobTarget target,
      RunClaim claim,
      EmploymentSpan span,
      EmployeeSalary salary,
      Map<UUID, Payslip> existingByEmp) {
    UUID unitId = span.unitOn(claim.month().atEndOfMonth());
    EmployeeRef ref =
        new EmployeeRef(
            span.id(),
            span.accountId(),
            unitId,
            span.code(),
            span.fullName(),
            claim.unitNames().getOrDefault(unitId, ""),
            salary == null,
            salary == null ? null : salary.getBankAccount(),
            salary == null ? null : salary.getBankName(),
            salary == null ? null : salary.getBankBranch());
    Payslip slip = existingByEmp.get(span.id());
    if (slip == null) {
      slip = new Payslip(target.groupId(), target.companyId(), target.runId(), ref);
    } else {
      slip.applyEmployee(ref);
    }
    ComputedPayslip computed =
        engine.compute(
            claim.prepared(),
            new EmployeeCalcInput(
                claim.timesheet().byEmployeeId().get(span.id()),
                claim.timesheet().standardWorkdays(),
                salary,
                slip.getBonusAmount(),
                slip.getOtherDeductionAmount()));
    slip.applyCalculation(computed.attendanceUnits(), computed.money());
    return slip;
  }

  private void finalizeRun(JobTarget target, RunClaim claim, RunTotals totals) {
    PayrollRun run = runs.lockByIdAndCompanyId(target.runId(), target.companyId()).orElse(null);
    if (run == null
        || run.getStatus() != PayrollRunStatus.DRAFT
        || run.getCalcGeneration() != target.generation()) {
      return;
    }
    List<UUID> currentIds = claim.spans().stream().map(EmploymentSpan::id).toList();
    if (currentIds.isEmpty()) {
      payslips.deleteAllByPayRunId(target.runId());
    } else if (payslips.countByPayRunId(target.runId()) > currentIds.size()) {
      payslips.deleteStaleByPayRunId(target.runId(), currentIds);
    }
    run.finishCalculation(currentIds.size(), totals);
    runs.saveAndFlush(run);
  }

  private void markFailed(StreamJob job, String error) {
    JobTarget target = JobTarget.from(job.fields());
    TenantContext ctx = TenantContext.companies(target.groupId(), Set.of(target.companyId()));
    tenant.runAs(
        ctx,
        () ->
            tx.executeWithoutResult(s ->
                runs.lockByIdAndCompanyId(target.runId(), target.companyId())
                    .filter(r ->
                        r.getStatus() == PayrollRunStatus.DRAFT
                            && r.getCalcGeneration() == target.generation())
                    .ifPresent(r -> {
                      r.failCalculation(error);
                      runs.saveAndFlush(r);
                    })));
  }

  private Map<UUID, EmployeeSalary> effectiveSalaries(
      UUID companyId, List<UUID> empIds, LocalDate asOf) {
    List<EmployeeSalary> all = salaries.findByCompanyIdAndEmployeeIdIn(companyId, empIds);
    Map<UUID, EmployeeSalary> effective = new LinkedHashMap<>();
    all.stream()
        .filter(s -> !s.getEffectiveFrom().isAfter(asOf))
        .sorted(Comparator.comparing(EmployeeSalary::getEffectiveFrom).reversed())
        .forEach(s -> effective.putIfAbsent(s.getEmployeeId(), s));
    return effective;
  }

  private record JobTarget(UUID groupId, UUID companyId, UUID runId, int generation) {
    static JobTarget from(Map<String, String> fields) {
      return new JobTarget(
          UUID.fromString(fields.get("groupId")),
          UUID.fromString(fields.get("companyId")),
          UUID.fromString(fields.get("runId")),
          Integer.parseInt(fields.get("generation")));
    }
  }

  private record BatchOutcome(boolean continued, long gross, long insurance, long pit, long net) {
    static final BatchOutcome ABORTED = new BatchOutcome(false, 0L, 0L, 0L, 0L);
  }

  private record RunClaim(
      YearMonth month,
      ClosedMonthTimesheet timesheet,
      PreparedRun prepared,
      List<EmploymentSpan> spans,
      Map<UUID, String> unitNames) {}
}
