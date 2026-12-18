package vn.hrmpig.payroll.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import vn.hrmpig.payroll.internal.dto.PayslipDetailPayload.PayslipLineDto;
import vn.hrmpig.payroll.internal.entity.PayrollCalcStatus;
import vn.hrmpig.payroll.internal.entity.PayrollRunStatus;

/** Request and response DTOs for payroll runs and payslips (US-34, US-35, US-36). */
public final class PayrollRunDtos {

  private PayrollRunDtos() {}

  /** Request to create a monthly payroll run. */
  public record CreatePayrollRunRequest(
      @NotBlank @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$") String month) {}

  /** Optimistic-lock payload for payroll run actions. */
  public record RunActionRequest(Long version) {}

  /** Request to reopen a closed payroll run with a mandatory reason (AC6, BR-29). */
  public record ReopenRunRequest(Long version, @Size(max = 500) String reason) {}

  /** Inline bonus / other-deduction adjustment on one payslip in a {@code DRAFT} run (AC3). */
  public record UpdateAdjustmentRequest(
      Long version,
      @NotNull @Min(0) @Max(100_000_000_000L) Long bonusAmount,
      @NotNull @Min(0) @Max(100_000_000_000L) Long otherDeductionAmount,
      @Size(max = 500) String adjustmentNote) {}

  /** One step in the frozen workflow approval timeline of a payroll run. */
  public record ApprovalStepDto(
      int position,
      String kind,
      String state,
      List<String> approverNames,
      String decidedByName,
      Instant decidedAt,
      String reason) {}

  /** Summary row of a payroll run for the company runs list. */
  public record PayrollRunSummaryResponse(
      UUID id,
      UUID companyId,
      String month,
      PayrollRunStatus status,
      PayrollCalcStatus calcStatus,
      int calcGeneration,
      int totalEmployees,
      int processedEmployees,
      long totalGross,
      long totalInsurance,
      long totalPit,
      long totalNet,
      int timesheetVersion,
      int formulaVersion,
      Instant submittedAt,
      Instant approvedAt,
      Instant closedAt,
      int reopenCount,
      long version) {}

  /** Detailed payroll run header, progress, audit metadata, and approval timeline. */
  public record PayrollRunDetailResponse(
      UUID id,
      UUID companyId,
      String month,
      PayrollRunStatus status,
      PayrollCalcStatus calcStatus,
      int calcGeneration,
      int totalEmployees,
      int processedEmployees,
      String calcError,
      UUID timesheetId,
      int timesheetVersion,
      UUID formulaSetId,
      int formulaVersion,
      long totalGross,
      long totalInsurance,
      long totalPit,
      long totalNet,
      UUID workflowRequestId,
      String submittedByName,
      Instant submittedAt,
      Instant approvedAt,
      String closedByName,
      Instant closedAt,
      String lastRejectionReason,
      String lastReopenReason,
      Instant reopenedAt,
      String reopenedByName,
      int reopenCount,
      long version,
      List<ApprovalStepDto> approvalSteps) {}

  /** Summary row of one employee's payslip in the HR review table. */
  public record PayslipSummaryResponse(
      UUID id,
      UUID payRunId,
      UUID employeeId,
      String employeeCode,
      String employeeName,
      String unitName,
      boolean missingSalaryProfile,
      BigDecimal standardUnits,
      BigDecimal workUnits,
      BigDecimal paidUnits,
      long bonusAmount,
      long otherDeductionAmount,
      long grossAmount,
      long insuranceAmount,
      long taxableIncomeAmount,
      long pitAmount,
      long netAmount,
      String adjustmentNote,
      long version) {}

  /** Full payslip breakdown for HR detail drawer and employee self-service view (US-36). */
  public record PayslipDetailResponse(
      UUID id,
      UUID payRunId,
      String month,
      PayrollRunStatus runStatus,
      UUID employeeId,
      String employeeCode,
      String employeeName,
      String unitName,
      boolean missingSalaryProfile,
      BigDecimal standardUnits,
      BigDecimal workUnits,
      BigDecimal paidUnits,
      long bonusAmount,
      long otherDeductionAmount,
      long grossAmount,
      long insuranceAmount,
      long taxableIncomeAmount,
      long pitAmount,
      long netAmount,
      String bankName,
      String bankBranch,
      String adjustmentNote,
      Map<String, BigDecimal> inputs,
      List<PayslipLineDto> items,
      long version) {}

  /** Summary row of one published payslip for the employee self-service view (US-36, UC-21). */
  public record MyPayslipSummaryResponse(
      UUID id,
      String month,
      Instant closedAt,
      BigDecimal standardUnits,
      BigDecimal paidUnits,
      long grossAmount,
      long insuranceAmount,
      long pitAmount,
      long netAmount) {}
}
