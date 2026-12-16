package vn.hrmpig.workflow.internal.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import vn.hrmpig.workflow.internal.dto.RequestApproverResponse;
import vn.hrmpig.workflow.internal.dto.RequestResponse;
import vn.hrmpig.workflow.internal.dto.RequestStepResponse;
import vn.hrmpig.workflow.internal.dto.RequestSummaryResponse;
import vn.hrmpig.workflow.internal.dto.RequestValueResponse;
import vn.hrmpig.workflow.internal.entity.Request;
import vn.hrmpig.workflow.internal.entity.RequestApprover;
import vn.hrmpig.workflow.internal.entity.RequestStep;

/** Maps request entities to API responses. */
final class RequestMapper {

  private RequestMapper() {}

  static RequestResponse toResponse(Request request, BigDecimal remainingLeave) {
    Map<Integer, List<RequestApproverResponse>> byStep =
        request.getApprovers().stream()
            .collect(
                Collectors.groupingBy(
                    RequestApprover::getPosition,
                    Collectors.mapping(
                        a ->
                            new RequestApproverResponse(
                                a.getAccountId(),
                                a.getEmployeeId(),
                                a.getName(),
                                a.getDelegatedFromAccountId(),
                                a.getDelegatedFromName()),
                        Collectors.toList())));
    List<RequestStep> rawSteps = request.getSteps();
    List<RequestStepResponse> steps = new ArrayList<>(rawSteps.size());
    for (int i = 0; i < rawSteps.size(); i++) {
      int position = i + 1;
      RequestStep step = rawSteps.get(i);
      steps.add(
          new RequestStepResponse(
              position,
              step.getKind(),
              step.getState(),
              step.getNote(),
              step.isCompanyHr(),
              byStep.getOrDefault(position, List.of()),
              step.getDecidedByAccountId(),
              step.getDecidedByName(),
              step.getDecidedAt(),
              step.getReason()));
    }
    List<RequestValueResponse> values =
        request.getValues().stream()
            .map(v ->
                new RequestValueResponse(v.getFieldId(), v.getLabel(), v.getType(), v.getValue()))
            .toList();
    return new RequestResponse(
        request.getId(),
        request.getCompanyId(),
        request.getRequestTypeId(),
        request.getTypeName(),
        request.getTemplateCode(),
        request.getSubmitterEmployeeId(),
        request.getSubmitterAccountId(),
        request.getSubmitterName(),
        request.getStatus(),
        request.getCurrentStep(),
        request.getFromDate(),
        request.getToDate(),
        request.getDays(),
        request.getSubmittedAt(),
        request.getDecidedAt(),
        request.getVersion(),
        remainingLeave,
        request.getQuotaSeq(),
        request.getQuotaLimit(),
        request.getRevokeReason(),
        request.getRevokedByName(),
        values,
        steps);
  }

  static RequestSummaryResponse toSummary(Request request, BigDecimal remainingLeave) {
    return new RequestSummaryResponse(
        request.getId(),
        request.getRequestTypeId(),
        request.getTypeName(),
        request.getTemplateCode(),
        request.getSubmitterEmployeeId(),
        request.getSubmitterName(),
        request.getStatus(),
        request.getCurrentStep(),
        request.getSteps().size(),
        request.getFromDate(),
        request.getToDate(),
        request.getDays(),
        request.getSubmittedAt(),
        request.getDecidedAt(),
        request.getVersion(),
        remainingLeave,
        request.getQuotaSeq(),
        request.getQuotaLimit());
  }
}
