package vn.hrmpig.workflow.internal.dto;

import java.util.List;
import vn.hrmpig.workflow.internal.entity.ApproverKind;

/**
 * One step of a previewed route.
 *
 * @param position position of the configured step, from 1
 * @param approverKind configured approver kind
 * @param outcome ASSIGNED, SKIPPED or UNASSIGNED
 * @param note why: NONE, CONDITION_NOT_MET, FROM_UNIT_HEAD, ESCALATED or NO_APPROVER
 * @param companyHr given to the company HR group (any one approves)
 * @param approvers who may approve
 */
public record PreviewStepResponse(
    int position,
    ApproverKind approverKind,
    String outcome,
    String note,
    boolean companyHr,
    List<RouteApproverResponse> approvers) {}
