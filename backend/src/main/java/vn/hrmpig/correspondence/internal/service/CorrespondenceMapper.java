package vn.hrmpig.correspondence.internal.service;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import vn.hrmpig.correspondence.internal.dto.ApprovalStepResponse;
import vn.hrmpig.correspondence.internal.dto.IncomingLetterDetailResponse;
import vn.hrmpig.correspondence.internal.dto.IncomingLetterSummaryResponse;
import vn.hrmpig.correspondence.internal.dto.LetterAssignmentResponse;
import vn.hrmpig.correspondence.internal.dto.OutgoingLetterDetailResponse;
import vn.hrmpig.correspondence.internal.dto.OutgoingLetterSummaryResponse;
import vn.hrmpig.correspondence.internal.dto.RegisterResponse;
import vn.hrmpig.correspondence.internal.entity.AssignmentStatus;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceAssignment;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceLetter;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceRegister;
import vn.hrmpig.workflow.WorkflowFacade;

/** Maps correspondence entities to API response records. */
final class CorrespondenceMapper {

  private CorrespondenceMapper() {}

  static RegisterResponse toRegister(CorrespondenceRegister register) {
    return new RegisterResponse(
        register.getId(),
        register.getDirection(),
        register.getName(),
        register.getCode(),
        register.getYear(),
        register.getCurrentNumber(),
        register.isActive(),
        register.isDefault(),
        register.getVersion());
  }

  static LetterAssignmentResponse toAssignment(
      CorrespondenceAssignment assignment, LocalDate today) {
    return new LetterAssignmentResponse(
        assignment.getId(),
        assignment.getPosition(),
        assignment.getAssignedByAccountId(),
        assignment.getAssignedByName(),
        assignment.getAssigneeEmployeeId(),
        assignment.getAssigneeAccountId(),
        assignment.getAssigneeName(),
        assignment.getInstruction(),
        assignment.getDueDate(),
        assignment.getStatus(),
        CorrespondenceRules.isOverdue(assignment.getStatus(), assignment.getDueDate(), today),
        assignment.getResultNote(),
        assignment.getCompletedAt(),
        assignment.getRemindedAt());
  }

  static IncomingLetterSummaryResponse toIncomingSummary(
      CorrespondenceLetter letter,
      String registerName,
      List<CorrespondenceAssignment> assignments,
      LocalDate today) {
    boolean hasOverdue =
        assignments.stream()
            .anyMatch(a -> CorrespondenceRules.isOverdue(a.getStatus(), a.getDueDate(), today));
    LocalDate nextDue =
        assignments.stream()
            .filter(a -> a.getStatus() == AssignmentStatus.PENDING)
            .map(CorrespondenceAssignment::getDueDate)
            .min(LocalDate::compareTo)
            .orElse(null);
    String currentAssignees =
        assignments.stream()
            .filter(a -> a.getStatus() == AssignmentStatus.PENDING)
            .map(CorrespondenceAssignment::getAssigneeName)
            .distinct()
            .collect(Collectors.joining(", "));
    return new IncomingLetterSummaryResponse(
        letter.getId(),
        letter.getRegisterId(),
        registerName,
        letter.getYear(),
        letter.getNumber(),
        letter.getFormattedNumber(),
        letter.getOriginalNumber(),
        letter.getDocumentDate(),
        letter.getReceivedDate(),
        letter.getSender(),
        letter.getSubject(),
        letter.getStatus(),
        hasOverdue,
        nextDue,
        currentAssignees.isEmpty() ? null : currentAssignees,
        letter.getVersion());
  }

  static IncomingLetterDetailResponse toIncomingDetail(
      CorrespondenceLetter letter,
      String registerName,
      List<CorrespondenceAssignment> assignments,
      LocalDate today) {
    List<LetterAssignmentResponse> assignmentResponses =
        assignments.stream().map(a -> toAssignment(a, today)).toList();
    boolean hasOverdue = assignmentResponses.stream().anyMatch(LetterAssignmentResponse::overdue);
    return new IncomingLetterDetailResponse(
        letter.getId(),
        letter.getCompanyId(),
        letter.getRegisterId(),
        registerName,
        letter.getYear(),
        letter.getNumber(),
        letter.getFormattedNumber(),
        letter.getOriginalNumber(),
        letter.getDocumentDate(),
        letter.getReceivedDate(),
        letter.getSender(),
        letter.getSubject(),
        letter.getContent(),
        letter.getScanAttachmentId(),
        letter.getScanAttachmentName(),
        letter.getStatus(),
        hasOverdue,
        assignmentResponses,
        letter.getCreatedAt(),
        letter.getUpdatedAt(),
        letter.getVersion());
  }

  static OutgoingLetterSummaryResponse toOutgoingSummary(
      CorrespondenceLetter letter, String registerName) {
    return new OutgoingLetterSummaryResponse(
        letter.getId(),
        letter.getRegisterId(),
        registerName,
        letter.getYear(),
        letter.getNumber(),
        letter.getFormattedNumber(),
        letter.getSubject(),
        letter.getRecipient(),
        letter.getAuthorEmployeeId(),
        letter.getAuthorAccountId(),
        letter.getAuthorName(),
        letter.getStatus(),
        letter.getNumberedAt(),
        letter.getPublishedAt(),
        letter.getCreatedAt(),
        letter.getVersion());
  }

  static OutgoingLetterDetailResponse toOutgoingDetail(
      CorrespondenceLetter letter, String registerName, List<WorkflowFacade.StepInfo> steps) {
    return new OutgoingLetterDetailResponse(
        letter.getId(),
        letter.getCompanyId(),
        letter.getRegisterId(),
        registerName,
        letter.getYear(),
        letter.getNumber(),
        letter.getFormattedNumber(),
        letter.getSubject(),
        letter.getContent(),
        letter.getRecipient(),
        letter.getAuthorEmployeeId(),
        letter.getAuthorAccountId(),
        letter.getAuthorName(),
        letter.getWorkflowRequestId(),
        letter.getLastRejectionReason(),
        letter.getNumberedAt(),
        letter.getPublishedAt(),
        letter.getPublishedByAccountId(),
        letter.getPublishedByName(),
        letter.getDraftAttachmentId(),
        letter.getDraftAttachmentName(),
        letter.getScanAttachmentId(),
        letter.getScanAttachmentName(),
        letter.getStatus(),
        toApprovalSteps(steps),
        letter.getCreatedAt(),
        letter.getUpdatedAt(),
        letter.getVersion());
  }

  static List<ApprovalStepResponse> toApprovalSteps(List<WorkflowFacade.StepInfo> steps) {
    if (steps == null || steps.isEmpty()) {
      return List.of();
    }
    return steps.stream()
        .map(s ->
            new ApprovalStepResponse(
                s.position(),
                s.kind(),
                s.state(),
                s.approverNames(),
                s.decidedByName(),
                s.decidedAt(),
                s.reason()))
        .toList();
  }
}
