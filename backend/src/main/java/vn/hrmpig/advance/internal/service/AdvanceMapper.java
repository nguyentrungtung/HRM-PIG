package vn.hrmpig.advance.internal.service;

import java.time.LocalDate;
import java.util.List;
import vn.hrmpig.advance.internal.dto.AdvanceDetailResponse;
import vn.hrmpig.advance.internal.dto.AdvanceStepResponse;
import vn.hrmpig.advance.internal.dto.AdvanceSummaryResponse;
import vn.hrmpig.advance.internal.dto.SettlementLineResponse;
import vn.hrmpig.advance.internal.entity.Advance;
import vn.hrmpig.advance.internal.entity.AdvanceSettlementLine;
import vn.hrmpig.workflow.WorkflowFacade;

/** Maps advance entities and workflow steps to API DTOs. */
final class AdvanceMapper {

  private AdvanceMapper() {}

  static AdvanceSummaryResponse toSummary(Advance a, LocalDate today) {
    return new AdvanceSummaryResponse(
        a.getId(),
        a.getCompanyId(),
        a.getCode(),
        a.getSubmitterEmployeeId(),
        a.getSubmitterName(),
        a.getCategory(),
        a.getPurpose(),
        a.getRequestedAmount(),
        a.getDisbursedAmount(),
        a.getSettlementDueDate(),
        a.getStatus(),
        AdvanceRules.isOverdue(a.getStatus(), a.getSettlementDueDate(), today),
        a.getCreatedAt(),
        a.getVersion());
  }

  static AdvanceDetailResponse toDetail(
      Advance a,
      LocalDate today,
      List<AdvanceSettlementLine> lines,
      List<WorkflowFacade.StepInfo> steps) {
    return new AdvanceDetailResponse(
        a.getId(),
        a.getCompanyId(),
        a.getCode(),
        a.getWorkflowRequestId(),
        a.getSubmitterEmployeeId(),
        a.getSubmitterAccountId(),
        a.getSubmitterName(),
        a.getCategory(),
        a.getPurpose(),
        a.getRequestedAmount(),
        a.getNeededDate(),
        a.getNote(),
        a.getStatus(),
        AdvanceRules.isOverdue(a.getStatus(), a.getSettlementDueDate(), today),
        a.getRejectionReason(),
        a.getDisbursedAmount(),
        a.getDisbursedDate(),
        a.getDisbursementMethod(),
        a.getDisbursedByName(),
        a.getDisbursementNote(),
        a.getSettlementDueDate(),
        a.getTotalSpent(),
        a.getDifferenceAmount(),
        a.getSettlementSubmittedAt(),
        a.getReturnReason(),
        a.getSettledAt(),
        a.getSettledByName(),
        a.getSettlementMethod(),
        a.getSettlementNote(),
        a.getCreatedAt(),
        a.getVersion(),
        lines.stream().map(AdvanceMapper::toLine).toList(),
        steps.stream().map(AdvanceMapper::toStep).toList());
  }

  private static SettlementLineResponse toLine(AdvanceSettlementLine l) {
    return new SettlementLineResponse(
        l.getId(),
        l.getPosition(),
        l.getDescription(),
        l.getPurchaseDate(),
        l.getAmount(),
        l.getReceiptAttachmentId(),
        l.getReceiptName(),
        l.getNoReceiptReason(),
        l.getAssetId(),
        l.getAssetCode());
  }

  private static AdvanceStepResponse toStep(WorkflowFacade.StepInfo s) {
    return new AdvanceStepResponse(
        s.position(),
        s.kind(),
        s.state(),
        s.approverNames(),
        s.decidedByName(),
        s.decidedAt(),
        s.reason());
  }
}
