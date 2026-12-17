package vn.hrmpig.payroll.internal.service;

import java.util.List;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.ApprovalStepDto;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayrollRunDetailResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayrollRunSummaryResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayslipDetailResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayslipSummaryResponse;
import vn.hrmpig.payroll.internal.dto.PayslipDetailPayload;
import vn.hrmpig.payroll.internal.entity.PayrollRun;
import vn.hrmpig.payroll.internal.entity.Payslip;
import vn.hrmpig.workflow.WorkflowFacade;

/** Pure DTO mapping helpers for payroll runs and payslips. */
final class PayrollRunMapper {

  private PayrollRunMapper() {}

  static PayrollRunSummaryResponse toSummary(PayrollRun r) {
    return new PayrollRunSummaryResponse(
        r.getId(),
        r.getCompanyId(),
        r.getMonth().toString(),
        r.getStatus(),
        r.getCalcStatus(),
        r.getCalcGeneration(),
        r.getTotalEmployees(),
        r.getProcessedEmployees(),
        r.getTotalGross(),
        r.getTotalInsurance(),
        r.getTotalPit(),
        r.getTotalNet(),
        r.getTimesheetVersion(),
        r.getFormulaVersion(),
        r.getSubmittedAt(),
        r.getApprovedAt(),
        r.getClosedAt(),
        r.getReopenCount(),
        r.getVersion());
  }

  static PayrollRunDetailResponse toDetail(PayrollRun r, List<WorkflowFacade.StepInfo> steps) {
    List<ApprovalStepDto> mappedSteps =
        steps.stream()
            .map(s ->
                new ApprovalStepDto(
                    s.position(),
                    s.kind(),
                    s.state(),
                    s.approverNames(),
                    s.decidedByName(),
                    s.decidedAt(),
                    s.reason()))
            .toList();
    return new PayrollRunDetailResponse(
        r.getId(),
        r.getCompanyId(),
        r.getMonth().toString(),
        r.getStatus(),
        r.getCalcStatus(),
        r.getCalcGeneration(),
        r.getTotalEmployees(),
        r.getProcessedEmployees(),
        r.getCalcError(),
        r.getTimesheetId(),
        r.getTimesheetVersion(),
        r.getFormulaSetId(),
        r.getFormulaVersion(),
        r.getTotalGross(),
        r.getTotalInsurance(),
        r.getTotalPit(),
        r.getTotalNet(),
        r.getWorkflowRequestId(),
        r.getSubmittedByName(),
        r.getSubmittedAt(),
        r.getApprovedAt(),
        r.getClosedByName(),
        r.getClosedAt(),
        r.getLastRejectionReason(),
        r.getLastReopenReason(),
        r.getReopenedAt(),
        r.getReopenedByName(),
        r.getReopenCount(),
        r.getVersion(),
        mappedSteps);
  }

  static PayslipSummaryResponse toPayslipSummary(Payslip p) {
    return new PayslipSummaryResponse(
        p.getId(),
        p.getPayRunId(),
        p.getEmployeeId(),
        p.getEmployeeCode(),
        p.getEmployeeName(),
        p.getUnitName(),
        p.isMissingSalaryProfile(),
        p.getStandardUnits(),
        p.getWorkUnits(),
        p.getPaidUnits(),
        p.getBonusAmount(),
        p.getOtherDeductionAmount(),
        p.getGrossAmount(),
        p.getInsuranceAmount(),
        p.getTaxableIncomeAmount(),
        p.getPitAmount(),
        p.getNetAmount(),
        p.getAdjustmentNote(),
        p.getVersion());
  }

  static PayslipDetailResponse toPayslipDetail(PayrollRun run, Payslip p, JsonMapper json) {
    PayslipDetailPayload detail =
        json.readValue(p.getDetailPayloadJson(), PayslipDetailPayload.class);
    return new PayslipDetailResponse(
        p.getId(),
        p.getPayRunId(),
        run.getMonth().toString(),
        run.getStatus(),
        p.getEmployeeId(),
        p.getEmployeeCode(),
        p.getEmployeeName(),
        p.getUnitName(),
        p.isMissingSalaryProfile(),
        p.getStandardUnits(),
        p.getWorkUnits(),
        p.getPaidUnits(),
        p.getBonusAmount(),
        p.getOtherDeductionAmount(),
        p.getGrossAmount(),
        p.getInsuranceAmount(),
        p.getTaxableIncomeAmount(),
        p.getPitAmount(),
        p.getNetAmount(),
        p.getBankName(),
        p.getBankBranch(),
        p.getAdjustmentNote(),
        detail.inputs(),
        detail.items(),
        p.getVersion());
  }
}
