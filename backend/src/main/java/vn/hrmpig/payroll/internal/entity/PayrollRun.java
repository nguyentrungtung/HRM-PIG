package vn.hrmpig.payroll.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Monthly payroll run aggregate of one company (US-34, US-35, BR-29, ADR-0005). */
@Entity
@Table(name = "pay_run")
public class PayrollRun extends CompanyScopedEntity {

  /** Snapshot metadata captured when creating or recalculating a payroll run. */
  public record RunConfigRef(
      UUID timesheetId,
      int timesheetVersion,
      UUID formulaSetId,
      int formulaVersion,
      UUID insuranceTableId,
      UUID pitTableId,
      UUID deductionTableId,
      String configSnapshotJson) {}

  /** Aggregate company-wide totals in VND. */
  public record RunTotals(long totalGross, long totalInsurance, long totalPit, long totalNet) {}

  @Column(name = "month", nullable = false, updatable = false)
  private LocalDate month;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private PayrollRunStatus status = PayrollRunStatus.DRAFT;

  @Enumerated(EnumType.STRING)
  @Column(name = "calc_status", nullable = false, length = 20)
  private PayrollCalcStatus calcStatus = PayrollCalcStatus.PENDING;

  @Column(name = "calc_generation", nullable = false)
  private int calcGeneration = 1;

  @Column(name = "total_employees", nullable = false)
  private int totalEmployees;

  @Column(name = "processed_employees", nullable = false)
  private int processedEmployees;

  @Column(name = "calc_error", length = 500)
  private String calcError;

  @Column(name = "timesheet_id", nullable = false)
  private UUID timesheetId;

  @Column(name = "timesheet_version", nullable = false)
  private int timesheetVersion;

  @Column(name = "formula_set_id", nullable = false)
  private UUID formulaSetId;

  @Column(name = "formula_version", nullable = false)
  private int formulaVersion;

  @Column(name = "insurance_table_id")
  private UUID insuranceTableId;

  @Column(name = "pit_table_id")
  private UUID pitTableId;

  @Column(name = "deduction_table_id")
  private UUID deductionTableId;

  @ColumnTransformer(write = "?::jsonb")
  @Column(name = "config_snapshot", nullable = false, columnDefinition = "jsonb")
  private String configSnapshotJson;

  @Column(name = "total_gross", nullable = false)
  private long totalGross;

  @Column(name = "total_insurance", nullable = false)
  private long totalInsurance;

  @Column(name = "total_pit", nullable = false)
  private long totalPit;

  @Column(name = "total_net", nullable = false)
  private long totalNet;

  @Column(name = "workflow_request_id")
  private UUID workflowRequestId;

  @Column(name = "submitted_by_account_id")
  private UUID submittedByAccountId;

  @Column(name = "submitted_by_name", length = 200)
  private String submittedByName;

  @Column(name = "submitted_at")
  private Instant submittedAt;

  @Column(name = "approved_at")
  private Instant approvedAt;

  @Column(name = "closed_at")
  private Instant closedAt;

  @Column(name = "closed_by_account_id")
  private UUID closedByAccountId;

  @Column(name = "closed_by_name", length = 200)
  private String closedByName;

  @Column(name = "last_rejection_reason", length = 500)
  private String lastRejectionReason;

  @Column(name = "last_reopen_reason", length = 500)
  private String lastReopenReason;

  @Column(name = "reopened_at")
  private Instant reopenedAt;

  @Column(name = "reopened_by_name", length = 200)
  private String reopenedByName;

  @Column(name = "reopen_count", nullable = false)
  private int reopenCount;

  /** Required by JPA. */
  protected PayrollRun() {}

  /** Creates a new {@code DRAFT} payroll run queued for calculation. */
  public PayrollRun(UUID groupId, UUID companyId, YearMonth month, RunConfigRef config) {
    super(groupId, companyId);
    this.month = month.atDay(1);
    applyConfig(config);
  }

  /** Refreshes config snapshot and bumps {@code calcGeneration} for a full recalculation. */
  public int queueRecalculation(RunConfigRef config) {
    applyConfig(config);
    this.calcGeneration++;
    this.calcStatus = PayrollCalcStatus.PENDING;
    this.processedEmployees = 0;
    this.calcError = null;
    return this.calcGeneration;
  }

  /** Marks async worker started with expected employee count. */
  public void startCalculating(int totalEmployees) {
    this.calcStatus = PayrollCalcStatus.CALCULATING;
    this.totalEmployees = totalEmployees;
    this.processedEmployees = 0;
    this.calcError = null;
  }

  /** Advances processed employee count after a batch commits. */
  public void recordProgress(int processed) {
    this.processedEmployees = Math.min(processed, this.totalEmployees);
  }

  /** Completes calculation with final aggregate company totals. */
  public void finishCalculation(int totalEmployees, RunTotals totals) {
    this.calcStatus = PayrollCalcStatus.READY;
    this.totalEmployees = totalEmployees;
    this.processedEmployees = totalEmployees;
    this.calcError = null;
    updateTotals(totals);
  }

  /** Records permanent calculation failure after exhausting stream retries. */
  public void failCalculation(String error) {
    this.calcStatus = PayrollCalcStatus.FAILED;
    this.calcError = error == null ? "Calculation failed" : truncate(error, 500);
  }

  /** Updates cached aggregate totals after inline or Excel bonus/deduction edits. */
  public void updateTotals(RunTotals totals) {
    this.totalGross = totals.totalGross();
    this.totalInsurance = totals.totalInsurance();
    this.totalPit = totals.totalPit();
    this.totalNet = totals.totalNet();
  }

  /** Adjusts cached aggregate totals in O(1) after a single inline payslip recalculation. */
  public void adjustTotals(long deltaGross, long deltaInsurance, long deltaPit, long deltaNet) {
    this.totalGross += deltaGross;
    this.totalInsurance += deltaInsurance;
    this.totalPit += deltaPit;
    this.totalNet += deltaNet;
  }

  /** Transitions {@code DRAFT -> PENDING_APPROVAL} linked to a workflow request. */
  public void markSubmitted(UUID requestId, UUID byAccountId, String byName, Instant at) {
    this.status = PayrollRunStatus.PENDING_APPROVAL;
    this.workflowRequestId = requestId;
    this.submittedByAccountId = byAccountId;
    this.submittedByName = byName;
    this.submittedAt = at;
    this.lastRejectionReason = null;
  }

  /** Transitions {@code PENDING_APPROVAL -> APPROVED} on final workflow approval. */
  public void markApproved(Instant at) {
    this.status = PayrollRunStatus.APPROVED;
    this.approvedAt = at;
  }

  /** Transitions {@code PENDING_APPROVAL -> DRAFT} on rejection or withdrawal. */
  public void returnToDraft(String rejectionReason) {
    this.status = PayrollRunStatus.DRAFT;
    this.approvedAt = null;
    this.lastRejectionReason = rejectionReason == null ? null : truncate(rejectionReason, 500);
  }

  /** Transitions {@code APPROVED -> CLOSED}, publishing payslips and unlocking bank exports. */
  public void markClosed(UUID byAccountId, String byName, Instant at) {
    this.status = PayrollRunStatus.CLOSED;
    this.closedByAccountId = byAccountId;
    this.closedByName = byName;
    this.closedAt = at;
  }

  /** Transitions {@code CLOSED -> DRAFT} with mandatory audit reason (AC6, BR-29). */
  public void markReopened(String reason, String byName, Instant at) {
    this.status = PayrollRunStatus.DRAFT;
    this.approvedAt = null;
    this.closedAt = null;
    this.closedByAccountId = null;
    this.closedByName = null;
    this.workflowRequestId = null;
    this.lastReopenReason = truncate(reason, 500);
    this.reopenedByName = byName;
    this.reopenedAt = at;
    this.reopenCount++;
  }

  private void applyConfig(RunConfigRef config) {
    this.timesheetId = config.timesheetId();
    this.timesheetVersion = config.timesheetVersion();
    this.formulaSetId = config.formulaSetId();
    this.formulaVersion = config.formulaVersion();
    this.insuranceTableId = config.insuranceTableId();
    this.pitTableId = config.pitTableId();
    this.deductionTableId = config.deductionTableId();
    this.configSnapshotJson = config.configSnapshotJson();
  }

  private static String truncate(String s, int max) {
    return s.length() <= max ? s : s.substring(0, max);
  }

  public YearMonth getMonth() {
    return YearMonth.from(month);
  }

  public PayrollRunStatus getStatus() {
    return status;
  }

  public PayrollCalcStatus getCalcStatus() {
    return calcStatus;
  }

  public int getCalcGeneration() {
    return calcGeneration;
  }

  public int getTotalEmployees() {
    return totalEmployees;
  }

  public int getProcessedEmployees() {
    return processedEmployees;
  }

  public String getCalcError() {
    return calcError;
  }

  public UUID getTimesheetId() {
    return timesheetId;
  }

  public int getTimesheetVersion() {
    return timesheetVersion;
  }

  public UUID getFormulaSetId() {
    return formulaSetId;
  }

  public int getFormulaVersion() {
    return formulaVersion;
  }

  public String getConfigSnapshotJson() {
    return configSnapshotJson;
  }

  public long getTotalGross() {
    return totalGross;
  }

  public long getTotalInsurance() {
    return totalInsurance;
  }

  public long getTotalPit() {
    return totalPit;
  }

  public long getTotalNet() {
    return totalNet;
  }

  public UUID getWorkflowRequestId() {
    return workflowRequestId;
  }

  public UUID getSubmittedByAccountId() {
    return submittedByAccountId;
  }

  public String getSubmittedByName() {
    return submittedByName;
  }

  public Instant getSubmittedAt() {
    return submittedAt;
  }

  public Instant getApprovedAt() {
    return approvedAt;
  }

  public Instant getClosedAt() {
    return closedAt;
  }

  public UUID getClosedByAccountId() {
    return closedByAccountId;
  }

  public String getClosedByName() {
    return closedByName;
  }

  public String getLastRejectionReason() {
    return lastRejectionReason;
  }

  public String getLastReopenReason() {
    return lastReopenReason;
  }

  public Instant getReopenedAt() {
    return reopenedAt;
  }

  public String getReopenedByName() {
    return reopenedByName;
  }

  public int getReopenCount() {
    return reopenCount;
  }
}
