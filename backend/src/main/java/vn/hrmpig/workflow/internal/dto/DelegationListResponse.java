package vn.hrmpig.workflow.internal.dto;

import java.util.List;

/** Delegations created by and assigned to the caller (US-15). */
public record DelegationListResponse(
    List<DelegationResponse> given, List<DelegationResponse> received) {}
